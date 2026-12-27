package com.superheroes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Puntos (para desbloquear), energia (para usar), enfriamientos y brillo. */
public final class Skills {
    private static final Map<UUID, Map<Skill, Integer>> COOLDOWNS = new HashMap<>();

    public static boolean has(ServerPlayer player, Skill skill) {
        return skill.hero.equals(Zatanna.heroClass(player))
                && (skill.parent == null || Zatanna.tag(player).getBoolean("u_" + skill.name()));
    }

    public static int maxEnergy(ServerPlayer player) {
        return has(player, Skill.BATERIA) || has(player, Skill.RESERVA) || has(player, Skill.BATERIA_T)
                || has(player, Skill.VETA) || has(player, Skill.PILA) || has(player, Skill.HAMBRE) ? 150 : 100;
    }

    public static int energy(ServerPlayer player) {
        CompoundTag tag = Zatanna.tag(player);
        return tag.contains("energia") ? tag.getInt("energia") : 100;
    }

    public static void setEnergy(ServerPlayer player, int value) {
        Zatanna.tag(player).putInt("energia", Math.clamp(value, 0, maxEnergy(player)));
    }

    public static int wait(ServerPlayer player, Skill skill) {
        int end = COOLDOWNS.getOrDefault(player.getUUID(), Map.of()).getOrDefault(skill, 0);
        return Math.max(0, end - player.server.getTickCount());
    }

    public static void cooldown(ServerPlayer player, Skill skill, int ticks) {
        COOLDOWNS.computeIfAbsent(player.getUUID(), id -> new HashMap<>())
                .put(skill, player.server.getTickCount() + ticks);
    }

    /** Comprueba desbloqueo, enfriamiento y energia. Avisa si algo falta. */
    public static boolean ready(ServerPlayer player, Skill skill) {
        if (ClassTraits.blocked(player)) Extras.say(player, "Tus poderes están saturados");
        else if (!has(player, skill)) Extras.say(player, skill.title + " está bloqueada (K)");
        else if (wait(player, skill) > 0) Extras.say(player, "Espera " + (wait(player, skill) / 20 + 1) + " s");
        else if (energy(player) < skill.cost) Extras.say(player, "Te falta energía");
        else return true;
        return false;
    }

    /** Para habilidades de un solo uso: cobra energia y pone el enfriamiento. */
    public static boolean use(ServerPlayer player, Skill skill) {
        if (!ready(player, skill)) return false;
        setEnergy(player, energy(player) - skill.cost);
        cooldown(player, skill, skill.cooldown);
        return true;
    }

    private static String pointsKey(ServerPlayer player) {
        return "puntos_" + Zatanna.heroClass(player);
    }

    public static void sendTree(ServerPlayer player, String screen) {
        String hero = Zatanna.heroClass(player);
        if (hero.isEmpty()) return;
        CompoundTag tag = Zatanna.tag(player);
        StringBuilder unlocked = new StringBuilder();
        for (Skill s : Skill.values()) if (has(player, s)) unlocked.append(s.name()).append(',');
        StringBuilder levels = new StringBuilder();
        for (Spell s : Spell.values()) levels.append(Spell.level(tag.getInt(s.name()))).append(',');
        PacketDistributor.sendToPlayer(player, new UiPayload(screen,
                hero + "|" + tag.getInt(pointsKey(player)) + "|" + unlocked + "|" + levels));
    }

    public static void buy(ServerPlayer player, String name) {
        Skill skill = Skill.find(name);
        if (skill == null || has(player, skill) || !skill.hero.equals(Zatanna.heroClass(player))) return;
        CompoundTag tag = Zatanna.tag(player);
        int points = tag.getInt(pointsKey(player));
        if (skill.parent != null && !has(player, skill.parent)) Extras.say(player, "Desbloquea antes el nodo anterior");
        else if (points < 1) Extras.say(player, "No tienes puntos de habilidad");
        else {
            tag.putInt(pointsKey(player), points - 1);
            tag.putBoolean("u_" + name, true);
        }
        sendTree(player, "tree");
    }

    public static void onLevel(PlayerXpEvent.LevelChange event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getLevels() > 0
                && !Zatanna.heroClass(player).isEmpty()) {
            CompoundTag tag = Zatanna.tag(player);
            tag.putInt(pointsKey(player), tag.getInt(pointsKey(player)) + event.getLevels());
        }
    }

    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        String hero = Zatanna.heroClass(player);
        updateGlow(player, hero.equals("magi") && (player.getAbilities().flying || Extras.dark(player)));
        if (hero.isEmpty() || player.tickCount % 4 != 0) return;

        // Debilidad de Geokinetic: en el aire recarga la mitad
        boolean airborne = hero.equals("geokinetic") && !player.onGround() && player.tickCount % 8 == 0;
        if (!OpticBlast.isBusy(player) && !airborne) {
            boolean sun = has(player, Skill.SOLAR) && player.level().isDay()
                    && player.level().canSeeSky(player.blockPosition());
            boolean fast = sun || has(player, Skill.FLUJO) || has(player, Skill.RECARGA)
                    || has(player, Skill.DINAMO) || has(player, Skill.METABOLISMO);
            setEnergy(player, energy(player) + (fast ? 2 : 1));
        }
        if (player.fallDistance > 3 && has(player, Skill.LEVITACION)) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20, 0, true, false));
        }
        if (player.getHealth() < player.getMaxHealth() * 0.3F && has(player, Skill.ESCUDO_AUTO)
                && wait(player, Skill.ESCUDO_AUTO) == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 2));
            cooldown(player, Skill.ESCUDO_AUTO, 20 * 60);
        }
        if (player.tickCount % 8 == 0) {
            PacketDistributor.sendToPlayer(player, new UiPayload("hud", energy(player) + "|"
                    + maxEnergy(player) + "|" + Zatanna.tag(player).getInt(pointsKey(player))));
        }
    }

    /** El color del contorno de Luminiscencia lo decide el equipo del marcador. */
    private static void updateGlow(ServerPlayer player, boolean glow) {
        Scoreboard board = player.server.getScoreboard();
        PlayerTeam team = board.getPlayerTeam("sh_magia");
        if (team == null) {
            team = board.addPlayerTeam("sh_magia");
            team.setColor(ChatFormatting.DARK_PURPLE);
        }
        String name = player.getScoreboardName();
        PlayerTeam current = board.getPlayersTeam(name);
        if (glow) {
            if (current == null) board.addPlayerToTeam(name, team);
            if (player.tickCount % 5 == 0) {
                player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 10, 0, true, false, false));
            }
        } else if (current == team) {
            board.removePlayerFromTeam(name, team);
        }
    }

    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer dodger && has(dodger, Skill.PREMONICION)
                && event.getSource().getEntity() != null && dodger.getRandom().nextFloat() < 0.15F) {
            event.setCanceled(true);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player && has(player, Skill.RESIST)
                && (event.getSource().is(DamageTypes.MAGIC) || event.getSource().is(DamageTypes.INDIRECT_MAGIC))) {
            event.setAmount(event.getAmount() * 0.5F);
        }
    }

    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("habilidad").requires(s -> s.hasPermission(2))
                .then(Commands.literal("todas").executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    for (Skill s : Skill.values()) {
                        if (s.hero.equals(Zatanna.heroClass(player))) Zatanna.tag(player).putBoolean("u_" + s.name(), true);
                    }
                    Extras.say(player, "Árbol completo desbloqueado");
                    return 1;
                }))
                .then(Commands.literal("desbloquear").then(Commands.argument("nombre", StringArgumentType.word())
                        .suggests((c, builder) -> {
                            for (Skill s : Skill.values()) builder.suggest(s.name().toLowerCase());
                            return builder.buildFuture();
                        })
                        .executes(c -> {
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            Skill skill = Skill.find(StringArgumentType.getString(c, "nombre"));
                            if (skill == null) return 0;
                            Zatanna.tag(player).putBoolean("u_" + skill.name(), true);
                            return 1;
                        })))
                .then(Commands.literal("puntos").then(Commands.argument("cantidad", IntegerArgumentType.integer(0, 100))
                        .executes(c -> {
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            Zatanna.tag(player).putInt(pointsKey(player), IntegerArgumentType.getInteger(c, "cantidad"));
                            return 1;
                        })))
                .then(Commands.literal("maestria").then(Commands.argument("nivel", IntegerArgumentType.integer(0, 4))
                        .executes(c -> {
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            int level = IntegerArgumentType.getInteger(c, "nivel");
                            for (Spell s : Spell.values()) Zatanna.tag(player).putInt(s.name(), Spell.xpFor(level));
                            return 1;
                        })))
                .then(Commands.literal("recargar").executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    setEnergy(player, maxEnergy(player));
                    COOLDOWNS.remove(player.getUUID());
                    return 1;
                }))
                .then(Commands.literal("reiniciar").executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    for (Skill s : Skill.values()) Zatanna.tag(player).remove("u_" + s.name());
                    for (Spell s : Spell.values()) Zatanna.tag(player).remove(s.name());
                    Zatanna.tag(player).remove(pointsKey(player));
                    return 1;
                })));
    }
}
