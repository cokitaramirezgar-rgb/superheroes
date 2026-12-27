package com.superheroes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.Pillager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Estado de Zatanna: heroe activo, maestria, minijuego, silencio y vuelo. */
public final class Zatanna {
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, Superheroes.MODID);
    private static final DeferredRegister<AttachmentType<?>> DATA =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Superheroes.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> SILENCE = EFFECTS.register("silencio",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x552266) {});

    private static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> ZATANNA =
            DATA.register("zatanna", () -> AttachmentType.builder(() -> new CompoundTag())
                    .serialize(CompoundTag.CODEC).copyOnDeath().build());

    private static final ResourceLocation FLY =
            ResourceLocation.fromNamespaceAndPath(Superheroes.MODID, "fly");
    private static final int TIME_LIMIT = 20 * 6;      // 6 segundos para escribir
    private static final int FAIL_COOLDOWN = 20 * 8;

    private record Pending(Spell spell, String keys, int deadline) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Integer> FAILED = new HashMap<>();

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
        Extras.register(modBus);
        DATA.register(modBus);

        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar("2");
            registrar.playToServer(ActionPayload.TYPE, ActionPayload.CODEC, (p, context) -> {
                if (context.player() instanceof ServerPlayer player) onAction(player, p.action(), p.data());
            });
            registrar.playToClient(UiPayload.TYPE, UiPayload.CODEC,
                    (p, context) -> ZatannaClient.receive(p));
        });

        NeoForge.EVENT_BUS.addListener(Zatanna::onCommands);
        NeoForge.EVENT_BUS.addListener(Zatanna::onTick);
        NeoForge.EVENT_BUS.addListener(Zatanna::onDamage);
        NeoForge.EVENT_BUS.addListener(Zatanna::onSpellCommand);
        NeoForge.EVENT_BUS.addListener(Skills::onCommands);
        NeoForge.EVENT_BUS.addListener(Mind::onCommands);
        NeoForge.EVENT_BUS.addListener(ClassTraits::onTick);
        NeoForge.EVENT_BUS.addListener(ClassTraits::onIncoming);
        NeoForge.EVENT_BUS.addListener(ClassTraits::onHit);
        NeoForge.EVENT_BUS.addListener(Powers::onServerTick);
        NeoForge.EVENT_BUS.addListener(Powers::onServerStopping);
        NeoForge.EVENT_BUS.addListener(Skills::onTick);
        NeoForge.EVENT_BUS.addListener(Skills::onLevel);
        NeoForge.EVENT_BUS.addListener(Skills::onIncoming);
        NeoForge.EVENT_BUS.addListener(SpellEffects::onServerTick);
        NeoForge.EVENT_BUS.addListener(SpellEffects::onServerStopping);
    }

    private static void onCommands(RegisterCommandsEvent event) {
        var root = Commands.literal("heroe").requires(source -> source.hasPermission(2));
        for (String name : new String[] {"zatanna", "project", "aetherium", "geokinetic",
                "chronoguard", "technocrat", "siphon", "ninguno"}) {
            root.then(Commands.literal(name).executes(c -> {
                setClass(c.getSource().getPlayerOrException(),
                        name.equals("zatanna") ? "magi" : name.equals("ninguno") ? "" : name);
                return 1;
            }));
        }
        event.getDispatcher().register(root);
    }

    public static String heroClass(ServerPlayer player) {
        return tag(player).getString("clase");
    }

    public static CompoundTag tag(ServerPlayer player) {
        return player.getData(ZATANNA.get());
    }

    public static void setClass(ServerPlayer player, String name) {
        tag(player).putString("clase", name);
        removeFlight(player);
        say(player, name.equals("magi") ? "Eres Homo Magi. K: árbol, Z: hechizos, C: lanzar"
                : name.isEmpty() ? "Ya no tienes clase" : "Nueva clase: " + name + ". K: árbol, X, B y Z: poderes");
    }

    private static boolean active(ServerPlayer player) {
        return heroClass(player).equals("magi");
    }

    static boolean hasHat(ServerPlayer player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(Extras.HAT.get());
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        if (active(player) && !player.hasEffect(Extras.INCAPACITY)) {
            AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
            if (flight != null && !flight.hasModifier(FLY)) {
                flight.addTransientModifier(new AttributeModifier(FLY, 1.0, AttributeModifier.Operation.ADD_VALUE));
            }
        }

        Pending pending = PENDING.get(player.getUUID());
        if (pending != null && now(player) > pending.deadline()) {
            PENDING.remove(player.getUUID());
            fail(player, pending.spell());
        }
    }

    static void removeFlight(ServerPlayer player) {
        AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight != null) flight.removeModifier(FLY);
        if (!player.isCreative() && !player.isSpectator()) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
    }

    /** Los saqueadores tienen 15% de probabilidad de silenciarte al herirte. */
    private static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getSource().getEntity() instanceof Pillager
                && active(player) && player.getRandom().nextFloat() < 0.15F) {
            player.addEffect(new MobEffectInstance(SILENCE, 20 * 8));
            say(player, "¡Te han silenciado!");
        }
    }

    /** /hechizo erif : acceso rapido por comando. */
    private static void onSpellCommand(RegisterCommandsEvent event) {
        var root = Commands.literal("hechizo");
        for (Spell spell : Spell.values()) {
            root.then(Commands.literal(spell.name().toLowerCase()).executes(c -> {
                ServerPlayer player = c.getSource().getPlayerOrException();
                if (canAct(player)) startCast(player, spell);
                return 1;
            }));
        }
        event.getDispatcher().register(root);
    }

    private static boolean canAct(ServerPlayer player) {
        return active(player) && player.isAlive() && !player.isSpectator()
                && !player.hasEffect(Extras.POSSESSED);
    }

    private static Spell spell(String name) {
        for (Spell s : Spell.values()) if (s.name().equals(name)) return s;
        return null;
    }

    private static void onAction(ServerPlayer player, String action, String data) {
        if (Special.onAction(player, action)) return;
        if (Continuum.onAction(player, action, data)) return;
        // El arbol es comun a las dos clases
        if (action.equals("tree")) { Skills.sendTree(player, "tree"); return; }
        if (action.equals("buy")) { Skills.buy(player, data); return; }
        if (!canAct(player)) return;
        CompoundTag tag = tag(player);

        switch (action) {
            case "menu" -> Skills.sendTree(player, "menu");
            case "select" -> {
                if (spell(data) != null) tag.putString("elegido", data);
            }
            case "bind" -> {
                String[] p = data.split(":");
                if (p.length == 2 && spell(p[1]) != null) {
                    tag.putString("rapido" + p[0], p[1]);
                    say(player, spell(p[1]).word + " en el acceso rápido " + p[0]);
                }
            }
            case "quick" -> {
                Spell quick = spell(tag.getString("rapido" + data));
                if (quick != null) startCast(player, quick);
                else say(player, "Acceso vacío: abre Z, apunta a un hechizo y pulsa " + data);
            }
            case "cast" -> {
                Spell chosen = spell(tag.getString("elegido"));
                startCast(player, chosen == null ? Spell.ERIF : chosen);
            }
            case "meditate" -> Extras.toggleMeditation(player);
            case "result" -> {
                Pending pending = PENDING.remove(player.getUUID());
                if (pending == null) return;
                if (player.hasEffect(SILENCE)) say(player, "Estás silenciada");
                else if (pending.keys().equals(data)) succeed(player, pending.spell());
                else fail(player, pending.spell());
            }
            default -> { }
        }
    }

    private static void startCast(ServerPlayer player, Spell spell) {
        UUID id = player.getUUID();
        if (PENDING.containsKey(id)) return;
        player.removeEffect(Extras.MEDITATING);
        if (player.hasEffect(SILENCE)) {
            say(player, "Estás silenciada");
            return;
        }
        if (FAILED.getOrDefault(id, 0) > now(player)) {
            say(player, "Aún te recuperas del fallo");
            return;
        }
        Skill skill = Skill.valueOf(spell.name());
        if (!Skills.ready(player, skill)) return;
        Skills.setEnergy(player, Skills.energy(player) - skill.cost);
        Skills.cooldown(player, skill, hasHat(player) ? skill.cooldown / 2 : skill.cooldown);

        int length = Spell.keys(Spell.level(tag(player).getInt(spell.name())));
        if (length > 0 && hasHat(player)) length--;
        if (length == 0) {
            succeed(player, spell);
            return;
        }
        String alphabet = "QWERTYUIOPASDFGHJKLZXCVBNM";
        StringBuilder keys = new StringBuilder();
        for (int i = 0; i < length; i++) {
            keys.append(alphabet.charAt(player.getRandom().nextInt(alphabet.length())));
        }
        PENDING.put(id, new Pending(spell, keys.toString(), now(player) + TIME_LIMIT + 10));
        PacketDistributor.sendToPlayer(player, new UiPayload("game", spell.word + "|" + keys));
    }

    private static void succeed(ServerPlayer player, Spell spell) {
        boolean boost = tag(player).getBoolean("potenciado");
        tag(player).remove("potenciado");
        int points = SpellEffects.cast(player, spell, boost);
        // Conjuracion inversa: 20% de recuperar energia
        if (Skills.has(player, Skill.ATNAC) && player.getRandom().nextFloat() < 0.2F) {
            Skills.setEnergy(player, Skills.energy(player) + 25);
        }
        if (points == 0) {
            say(player, spell.word + " no tuvo efecto");
            return;
        }
        int before = Spell.level(tag(player).getInt(spell.name()));
        tag(player).putInt(spell.name(), tag(player).getInt(spell.name()) + points);
        int after = Spell.level(tag(player).getInt(spell.name()));
        say(player, after > before ? "¡" + spell.title + " subió a maestría " + after + "!" : "¡" + spell.word);
    }

    private static void fail(ServerPlayer player, Spell spell) {
        FAILED.put(player.getUUID(), now(player) + FAIL_COOLDOWN);
        var others = java.util.Arrays.stream(Spell.values())
                .filter(s -> s != spell && Skills.has(player, Skill.valueOf(s.name()))).toList();
        switch (player.getRandom().nextInt(3)) {
            case 0 -> say(player, "El hechizo falló");
            case 1 -> {
                if (others.isEmpty()) return;
                Spell other = others.get(player.getRandom().nextInt(others.size()));
                SpellEffects.cast(player, other, false);
                say(player, "¡Salió otro hechizo: " + other.word);
            }
            default -> {
                player.hurt(player.damageSources().magic(), 4.0F);
                say(player, "¡El hechizo se volvió contra ti!");
            }
        }
    }

    private static int now(ServerPlayer player) {
        return player.server.getTickCount();
    }

    private static void say(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}
