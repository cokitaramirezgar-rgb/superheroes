package com.superheroes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Clases, objetos, incapacidad, meditacion y posesion. */
public final class Extras {
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, Superheroes.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Superheroes.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Superheroes.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> INCAPACITY = effect("incapacidad", 0x777777);
    public static final DeferredHolder<MobEffect, MobEffect> MEDITATING = effect("meditacion", 0x66CCFF);
    public static final DeferredHolder<MobEffect, MobEffect> POSSESSED = effect("posesion", 0x101040);

    public static final DeferredHolder<EntityType<?>, EntityType<MindBody>> BODY = ENTITIES.register("cuerpo",
            () -> EntityType.Builder.of(MindBody::new, MobCategory.MISC).sized(0.6F, 1.95F).build("cuerpo"));
    public static final DeferredHolder<EntityType<?>, EntityType<DarkSelf>> DARK = ENTITIES.register("zatanna_oscura",
            () -> EntityType.Builder.of(DarkSelf::new, MobCategory.MONSTER).sized(0.6F, 1.95F).build("zatanna_oscura"));

    public static final DeferredItem<VisorItem> HAT =
            ITEMS.registerItem("sombrero", VisorItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> GRIMOIRE =
            ITEMS.registerItem("grimorio", p -> classItem(p, "magi"), new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> GENE =
            ITEMS.registerItem("gen_project", p -> classItem(p, "project"), new Item.Properties().stacksTo(1));

    private static final String[] NEW_CLASSES = {"aetherium", "geokinetic", "chronoguard", "technocrat", "siphon"};
    private static final java.util.List<DeferredItem<Item>> CLASS_ITEMS = java.util.Arrays.stream(NEW_CLASSES)
            .map(name -> ITEMS.<Item>registerItem("emblema_" + name, p -> classItem(p, name), new Item.Properties().stacksTo(1)))
            .toList();

    private static final int MEDITATION_TIME = 20 * 5;
    private static final Map<UUID, Integer> MEDITATION = new HashMap<>();

    private static DeferredHolder<MobEffect, MobEffect> effect(String name, int color) {
        return EFFECTS.register(name, () -> new MobEffect(MobEffectCategory.NEUTRAL, color) {});
    }

    private static Item classItem(Item.Properties properties, String name) {
        return new Item(properties) {
            @Override
            public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                ItemStack stack = player.getItemInHand(hand);
                if (player instanceof ServerPlayer server) {
                    if (Zatanna.heroClass(server).equals(name)) return InteractionResultHolder.fail(stack);
                    Zatanna.setClass(server, name);
                    stack.consume(1, player);
                }
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
        };
    }

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        Continuum.register(modBus);
        Special.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(BODY.get(), MindBody.createMobAttributes().build());
            event.put(DARK.get(), DarkSelf.attributes().build());
        });
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.COMBAT) {
                event.accept(HAT.get());
                event.accept(GRIMOIRE.get());
                event.accept(GENE.get());
                CLASS_ITEMS.forEach(item -> event.accept(item.get()));
            }
        });
        NeoForge.EVENT_BUS.addListener(Extras::onLogin);
        NeoForge.EVENT_BUS.addListener(Extras::onLogout);
        NeoForge.EVENT_BUS.addListener(Extras::onTick);
        NeoForge.EVENT_BUS.addListener(Extras::onDamage);
        NeoForge.EVENT_BUS.addListener(Extras::onDeath);
    }

    /** Magia oscura: en el Nether siempre; fuera, con poca vida. */
    public static boolean dark(ServerPlayer player) {
        float limit = Zatanna.tag(player).getBoolean("domada") ? 0.6F : 0.3F;
        return player.level().dimension() == Level.NETHER
                || player.getHealth() <= player.getMaxHealth() * limit;
    }

    public static void toggleMeditation(ServerPlayer player) {
        if (player.hasEffect(MEDITATING)) {
            player.removeEffect(MEDITATING);
        } else if (player.isShiftKeyDown() && !player.hasEffect(INCAPACITY) && !Mind.inMind(player)) {
            MEDITATION.put(player.getUUID(), 0);
            player.addEffect(new MobEffectInstance(MEDITATING, MEDITATION_TIME + 40));
            player.setNoGravity(true);
            player.setDeltaMovement(0, 0.08, 0);
            player.hurtMarked = true;
        }
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.setNoGravity(false);
        player.removeEffect(MEDITATING);
        if (Mind.inMind(player)) Mind.returnPlayer(player);

        // Sorteo unico al entrar por primera vez: 5% de cada una de las 7 clases
        if (!Zatanna.tag(player).getBoolean("sorteado")) {
            Zatanna.tag(player).putBoolean("sorteado", true);
            int roll = player.getRandom().nextInt(100);
            if (roll < 35) {
                String[] all = {"magi", "project", "aetherium", "geokinetic", "chronoguard", "technocrat", "siphon"};
                Zatanna.setClass(player, all[roll / 5]);
            }
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) Mind.cleanUp(player.getUUID());
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        UUID id = player.getUUID();

        if (player.hasEffect(INCAPACITY)) {
            Zatanna.removeFlight(player);
            player.removeEffect(MobEffects.MOVEMENT_SPEED);
            player.removeEffect(MobEffects.JUMP);
            player.removeEffect(MobEffects.SLOW_FALLING);
            player.stopFallFlying();
        }

        Integer time = MEDITATION.get(id);
        if (time != null) {
            if (!player.hasEffect(MEDITATING)) {
                MEDITATION.remove(id);
                player.setNoGravity(false);
            } else if (time >= MEDITATION_TIME) {
                MEDITATION.remove(id);
                player.removeEffect(MEDITATING);
                player.setNoGravity(false);
                if (dark(player) && !Zatanna.tag(player).getBoolean("domada")) {
                    Mind.enter(player);
                } else {
                    Zatanna.tag(player).putBoolean("potenciado", true);
                    say(player, "Meditación completa: tu próximo hechizo está potenciado");
                }
            } else {
                if (time == 10) {
                    player.setDeltaMovement(0, 0, 0);
                    player.hurtMarked = true;
                }
                MEDITATION.put(id, time + 1);
            }
        }

        // La arena de almas dana a los Homo Magi
        if (player.tickCount % 20 == 0 && Zatanna.heroClass(player).equals("magi")
                && player.onGround() && player.getBlockStateOn().is(Blocks.SOUL_SAND)) {
            player.hurt(player.damageSources().magic(), 2.0F);
        }

        if (player.hasEffect(POSSESSED)) rampage(player);
        Mind.tick(player);
    }

    /** Sin control: persigue y ataca lo que tenga cerca y lanza hechizos al azar. */
    private static void rampage(ServerPlayer player) {
        LivingEntity target = player.level().getNearestEntity(
                player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(16),
                        e -> e != player && e.isAlive() && !e.isSpectator() && e.isAttackable()),
                net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat(),
                player, player.getX(), player.getY(), player.getZ());
        if (target == null) return;

        if (player.tickCount % 4 == 0) {
            player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
            var toward = target.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(0.3);
            player.setDeltaMovement(toward.x, player.horizontalCollision ? 0.42 : player.getDeltaMovement().y, toward.z);
            player.hurtMarked = true;
        }
        if (player.tickCount % 12 == 0 && player.distanceTo(target) < 3.5F) {
            player.attack(target);
            player.swing(InteractionHand.MAIN_HAND, true);
        }
        if (player.tickCount % 50 == 0) {
            Spell spell = Spell.values()[player.getRandom().nextInt(Spell.values().length)];
            SpellEffects.cast(player, spell, false);
        }
    }

    private static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.hasEffect(MEDITATING)) {
            player.removeEffect(MEDITATING);
            say(player, "Meditación interrumpida");
        }
        // Los vindicadores pueden incapacitarte (15%)
        if (event.getSource().getEntity() instanceof Vindicator
                && !Zatanna.heroClass(player).isEmpty() && player.getRandom().nextFloat() < 0.15F) {
            player.addEffect(new MobEffectInstance(INCAPACITY, 20 * 8));
        }
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof DarkSelf boss) {
            Mind.won(boss);
        } else if (event.getEntity() instanceof ServerPlayer player && Mind.inMind(player)) {
            // Perder en la mente no mata: te arrebata el control
            event.setCanceled(true);
            Mind.lost(player);
        }
    }

    static void say(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}
