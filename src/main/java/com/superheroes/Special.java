package com.superheroes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Evoker;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 2.0: el Vacio y las Artes Prohibidas, la Estrella Cosmica y el descontrol optico. */
public final class Special {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Superheroes.MODID);
    private static final DeferredItem<Item> VOID = ITEMS.registerItem("vacio", Special::voidItem, new Item.Properties());
    private static final DeferredItem<Item> STAR = ITEMS.registerItem("estrella_cosmica", Special::starItem,
            new Item.Properties().stacksTo(1).fireResistant());

    private enum Art {
        COLMILLOS("Invocación de colmillos", 30, 8),
        VEX("Sirvientes vex", 50, 45),
        PULSO("Pulso oscuro", 40, 15),
        DRENAJE("Drenaje de almas", 35, 20),
        BRECHA("Brecha sombría", 45, 25);

        final String title;
        final int cost, seconds;

        Art(String title, int cost, int seconds) {
            this.title = title;
            this.cost = cost;
            this.seconds = seconds;
        }
    }

    private static final class Outbreak {
        int ticks, grade;
    }

    private static final ResourceLocation FLY =
            ResourceLocation.fromNamespaceAndPath(Superheroes.MODID, "vuelo_cosmico");
    private static final Map<UUID, Map<Art, Integer>> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Outbreak> OUTBREAKS = new HashMap<>();

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.COMBAT) {
                event.accept(VOID.get());
                event.accept(STAR.get());
            }
        });
        NeoForge.EVENT_BUS.addListener(Special::onTick);
        NeoForge.EVENT_BUS.addListener(Special::onIncoming);
        NeoForge.EVENT_BUS.addListener(Special::onDeath);
        NeoForge.EVENT_BUS.addListener(Special::onTarget);
        NeoForge.EVENT_BUS.addListener(Special::onCommands);
    }

    // ---------- Objetos ----------

    private static boolean learns(ServerPlayer player) {
        String hero = Zatanna.heroClass(player);
        return hero.equals("magi") || hero.equals("aetherium");
    }

    /** Usar un Vacio ensena la siguiente Arte Prohibida. */
    private static Item voidItem(Item.Properties properties) {
        return new Item(properties) {
            @Override
            public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                ItemStack stack = player.getItemInHand(hand);
                if (player instanceof ServerPlayer server) {
                    var tag = Zatanna.tag(server);
                    int known = tag.getInt("artes");
                    if (!learns(server)) say(server, "El Vacío no te responde");
                    else if (known >= Art.values().length) say(server, "Ya dominas todas las Artes Prohibidas");
                    else {
                        tag.putInt("artes", known + 1);
                        tag.putInt("arte", known);
                        stack.consume(1, player);
                        say(server, "Aprendiste: " + Art.values()[known].title + " (U lanzar, Y cambiar)");
                    }
                }
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
        };
    }

    private static Item starItem(Item.Properties properties) {
        return new Item(properties) {
            @Override
            public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                ItemStack stack = player.getItemInHand(hand);
                if (player instanceof ServerPlayer server) {
                    if (!Zatanna.heroClass(server).equals("siphon")) say(server, "Solo un Siphon puede absorberla");
                    else if (Zatanna.tag(server).getBoolean("cosmico")) say(server, "Ya ascendiste");
                    else {
                        Zatanna.tag(server).putBoolean("cosmico", true);
                        stack.consume(1, player);
                        server.serverLevel().sendParticles(ParticleTypes.END_ROD,
                                server.getX(), server.getY() + 1, server.getZ(), 200, 0.5, 1, 0.5, 0.2);
                        say(server, "¡Ascensión Cósmica! Pulsa O para activarla");
                    }
                }
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
        };
    }

    // ---------- Acciones ----------

    public static boolean onAction(ServerPlayer player, String action) {
        if (!action.equals("art_next") && !action.equals("art_cast") && !action.equals("cosmic")) return false;
        if (!player.isAlive() || player.isSpectator() || player.hasEffect(Extras.POSSESSED)) return true;
        var tag = Zatanna.tag(player);

        if (action.equals("cosmic")) {
            if (Zatanna.heroClass(player).equals("siphon") && tag.getBoolean("cosmico")) {
                boolean on = !tag.getBoolean("cosmico_on") && Skills.energy(player) >= 20;
                tag.putBoolean("cosmico_on", on);
                say(player, on ? "Forma cósmica activada" : "Forma cósmica desactivada");
            }
            return true;
        }
        int known = tag.getInt("artes");
        if (!learns(player) || known == 0) {
            say(player, "No conoces ningún Arte Prohibida");
            return true;
        }
        int index = Math.clamp(tag.getInt("arte"), 0, known - 1);
        if (action.equals("art_next")) {
            index = (index + 1) % known;
            tag.putInt("arte", index);
            say(player, "Arte Prohibida: " + Art.values()[index].title);
        } else {
            castArt(player, Art.values()[index]);
        }
        return true;
    }

    private static void castArt(ServerPlayer player, Art art) {
        int now = player.server.getTickCount();
        var mine = COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
        if (player.hasEffect(Zatanna.SILENCE)) say(player, "Estás silenciada");
        else if (Zatanna.heroClass(player).equals("magi") && !Extras.dark(player)) say(player, "Exige Magia Oscura");
        else if (mine.getOrDefault(art, 0) > now) say(player, "Espera " + ((mine.get(art) - now) / 20 + 1) + " s");
        else if (Skills.energy(player) < art.cost) say(player, "Te falta energía");
        else if (!perform(player, art)) say(player, "Sin objetivo");
        else {
            Skills.setEnergy(player, Skills.energy(player) - art.cost);
            mine.put(art, now + art.seconds * 20);
            say(player, art.title);
        }
    }

    private static List<LivingEntity> enemies(ServerPlayer player, double radius) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
                e -> e instanceof Enemy && e.isAlive() && !e.getPersistentData().hasUUID("sh_amo"));
    }

    private static boolean perform(ServerPlayer player, Art art) {
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.PLAYERS, 1, 1);
        switch (art) {
            case COLMILLOS -> {
                Vec3 ahead = player.getLookAngle().multiply(1, 0, 1).normalize();
                float yaw = (float) Math.atan2(ahead.z, ahead.x);
                for (int i = 1; i <= 12; i++) {
                    Vec3 p = player.position().add(ahead.scale(i * 1.2));
                    level.addFreshEntity(new EvokerFangs(level, p.x, player.getY(), p.z, yaw, i, player));
                }
            }
            case VEX -> {
                for (int i = 0; i < 3; i++) {
                    Vex vex = EntityType.VEX.create(level);
                    vex.moveTo(player.getX(), player.getY() + 2, player.getZ(), 0, 0);
                    vex.getPersistentData().putUUID("sh_amo", player.getUUID());
                    vex.setLimitedLife(20 * 20);
                    level.addFreshEntity(vex);
                }
            }
            case PULSO, DRENAJE -> {
                var targets = enemies(player, art == Art.PULSO ? 7 : 9);
                if (targets.isEmpty()) return false;
                for (LivingEntity e : targets) {
                    e.hurt(player.damageSources().indirectMagic(player, player), art == Art.PULSO ? 14 : 6);
                    if (art == Art.DRENAJE) player.heal(2);
                    else e.addEffect(new MobEffectInstance(MobEffects.WITHER, 100));
                    level.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY() + 1, e.getZ(), 15, 0.3, 0.5, 0.3, 0.02);
                }
            }
            case BRECHA -> {
                var targets = enemies(player, 16);
                if (targets.isEmpty()) return false;
                Vec3 center = player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(6));
                for (LivingEntity e : targets) {
                    Vec3 pull = center.subtract(e.position()).scale(0.2);
                    e.setDeltaMovement(pull.x, 0.4, pull.z);
                    e.hurtMarked = true;
                }
                level.sendParticles(ParticleTypes.PORTAL, center.x, center.y + 1, center.z, 300, 0.5, 1, 0.5, 1);
            }
        }
        return true;
    }

    // ---------- Descontrol optico ----------

    public static boolean uncontrolled(ServerPlayer player) {
        return OUTBREAKS.containsKey(player.getUUID());
    }

    private static void outbreak(ServerPlayer player, int grade) {
        if (grade == 1) {
            Zatanna.tag(player).putBoolean("desvio", true);
            say(player, "Tu visión tiembla...");
            return;
        }
        Outbreak o = new Outbreak();
        o.grade = grade;
        o.ticks = grade == 2 ? 60 : 160;
        OUTBREAKS.put(player.getUUID(), o);
        say(player, grade == 2 ? "¡Pierdes el control de tus ojos!" : "¡DESCONTROL ÓPTICO GRAVE!");
    }

    /** Descontrol leve: el siguiente disparo sale desviado. */
    public static void deviate(ServerPlayer player) {
        if (!Zatanna.tag(player).getBoolean("desvio")) return;
        Zatanna.tag(player).remove("desvio");
        float offset = player.getRandom().nextBoolean() ? 12 : -12;
        player.teleportTo(player.serverLevel(), player.getX(), player.getY(), player.getZ(),
                player.getYRot() + offset, player.getXRot());
    }

    private static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getSource().is(DamageTypes.FALL)
                || !Zatanna.heroClass(player).equals("project") || uncontrolled(player)) return;
        // El visor reduce la probabilidad a la mitad
        float chance = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)
                .is(Superheroes.VISOR.get()) ? 0.15F : 0.30F;
        if (player.getRandom().nextFloat() >= chance) return;
        float damage = event.getAmount();
        outbreak(player, damage < 5 ? 1 : damage < 10 ? 2 : 3);
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Outbreak o = OUTBREAKS.get(player.getUUID());
        if (o != null) {
            if (!player.isAlive() || !Zatanna.heroClass(player).equals("project") || --o.ticks <= 0) {
                OUTBREAKS.remove(player.getUUID());
                if (player.isAlive()) say(player, "Recuperas el control");
            } else if (o.grade == 2 || o.ticks % 30 < 15) {
                OpticBlast.fire(player, BeamMode.NORMAL);
            }
        }

        var tag = Zatanna.tag(player);
        boolean on = tag.getBoolean("cosmico_on") && Zatanna.heroClass(player).equals("siphon") && player.isAlive();
        if (on && player.tickCount % 5 == 0) {
            // Gasta mas de lo que se recarga: no dura para siempre
            Skills.setEnergy(player, Skills.energy(player) - 2);
            if (Skills.energy(player) <= 0) {
                tag.putBoolean("cosmico_on", false);
                say(player, "La forma cósmica se agota");
            }
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 15, 1, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 15, 1, true, false));
            player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1, player.getZ(), 2, 0.4, 0.6, 0.4, 0.01);
        }
        AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight == null) return;
        boolean fly = on && !player.hasEffect(Extras.INCAPACITY);
        if (fly && !flight.hasModifier(FLY)) {
            flight.addTransientModifier(new AttributeModifier(FLY, 1.0, AttributeModifier.Operation.ADD_VALUE));
        } else if (!fly && flight.hasModifier(FLY)) {
            flight.removeModifier(FLY);
            if (!player.isCreative() && !player.isSpectator()) {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
    }

    /** Superfuerza: en forma cosmica, golpear agachado lanza al enemigo por los aires. */
    public static void onCosmicHit(ServerPlayer player, LivingEntity target) {
        if (!Zatanna.tag(player).getBoolean("cosmico_on") || !player.isShiftKeyDown()) return;
        Vec3 look = player.getLookAngle();
        target.setDeltaMovement(look.x * 2, 1.0, look.z * 2);
        target.hurtMarked = true;
    }

    // ---------- Vacio y vex ----------

    private static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Evoker evoker && evoker.level() instanceof ServerLevel level
                && event.getSource().getEntity() instanceof ServerPlayer
                && evoker.getRandom().nextFloat() < 0.35F) {
            Block.popResource(level, evoker.blockPosition(), new ItemStack(VOID.get()));
        }
    }

    /** Los vex invocados nunca atacan a jugadores ni a otros sirvientes. */
    private static void onTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Vex vex) || !vex.getPersistentData().hasUUID("sh_amo")) return;
        LivingEntity next = event.getNewAboutToBeSetTarget();
        if (next instanceof Player || (next != null && next.getPersistentData().hasUUID("sh_amo"))) {
            event.setCanceled(true);
            return;
        }
        if (next == null) {
            vex.level().getEntitiesOfClass(LivingEntity.class, vex.getBoundingBox().inflate(16),
                    e -> e != vex && e instanceof Enemy && !e.getPersistentData().hasUUID("sh_amo"))
                    .stream().findFirst().ifPresent(event::setNewAboutToBeSetTarget);
        }
    }

    private static void onCommands(RegisterCommandsEvent event) {
        var root = Commands.literal("descontrol").requires(s -> s.hasPermission(2));
        String[] grades = {"leve", "moderado", "grave"};
        for (int i = 0; i < grades.length; i++) {
            int grade = i + 1;
            root.then(Commands.literal(grades[i]).executes(c -> {
                ServerPlayer player = c.getSource().getPlayerOrException();
                if (Zatanna.heroClass(player).equals("project")) outbreak(player, grade);
                return 1;
            }));
        }
        event.getDispatcher().register(root);
    }

    /** Los vex sin objetivo buscan uno cada segundo. */
    public static void guide(ServerPlayer player) {
        if (player.tickCount % 20 != 0) return;
        for (Vex vex : player.level().getEntitiesOfClass(Vex.class, player.getBoundingBox().inflate(32),
                v -> player.getUUID().equals(v.getPersistentData().hasUUID("sh_amo")
                        ? v.getPersistentData().getUUID("sh_amo") : null))) {
            if (vex.getTarget() == null) {
                enemies(player, 16).stream().findFirst().ifPresent(vex::setTarget);
            }
        }
    }

    private static void say(ServerPlayer player, String text) {
        Extras.say(player, text);
    }
}
