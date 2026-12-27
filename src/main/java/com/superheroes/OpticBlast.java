package com.superheroes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Toda la logica de los ataques. Corre solo en el servidor. */
public final class OpticBlast {
    private static final double RANGE = 32.0;
    private static final int MAX_ENERGY = 100;
    private static final int ULTI_CHARGE = 20;          // 1 segundo de carga
    private static final int ULTI_DURATION = 60;        // 3 segundos disparando
    private static final int ULTI_COOLDOWN = 20 * 60;   // 60 segundos
    private static final int BLINDNESS = 20 * 10;       // 10 segundos

    private static final Map<UUID, BeamMode> HELD = new HashMap<>();
    private static final Map<UUID, Integer> ENERGY = new HashMap<>();
    private static final Map<UUID, Integer> ULTI = new HashMap<>();      // ticks transcurridos
    private static final Map<UUID, Integer> COOLDOWN = new HashMap<>();  // tick del servidor

    public static void onKey(Player sender, int id, boolean down) {
        if (!(sender instanceof ServerPlayer player)) return;
        UUID uuid = player.getUUID();
        BeamMode mode = BeamMode.byId(id);

        if (mode == BeamMode.ULTI) {
            if (down) startUlti(player);
        } else if (down) {
            HELD.put(uuid, mode);
        } else {
            HELD.remove(uuid, mode);
        }
    }

    private static boolean canUsePower(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && Zatanna.heroClass(player).equals("project")
                && !player.hasEffect(Extras.POSSESSED);
    }

    private static void startUlti(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!canUsePower(player) || ULTI.containsKey(uuid)) return;

        int wait = COOLDOWN.getOrDefault(uuid, 0) - player.server.getTickCount();
        if (wait > 0) {
            message(player, Component.translatable("message.superheroes.espera", wait / 20 + 1));
        } else if (ENERGY.getOrDefault(uuid, MAX_ENERGY) < MAX_ENERGY) {
            message(player, Component.translatable("message.superheroes.sin_energia"));
        } else {
            HELD.remove(uuid);
            ULTI.put(uuid, 0);
            sound(player, SoundEvents.WARDEN_SONIC_CHARGE, 1.0F);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        HELD.remove(id);
        ENERGY.remove(id);
        ULTI.remove(id);
        // El enfriamiento se conserva para que no se pueda saltar reconectando
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();

        if (ULTI.containsKey(id)) {
            tickUlti(player);
            return;
        }

        int energy = ENERGY.getOrDefault(id, MAX_ENERGY);
        BeamMode mode = HELD.get(id);

        if (mode != null && energy > 0 && canUsePower(player)) {
            fire(player, mode);
            energy = Math.max(0, energy - mode.cost);
            if (energy == 0) HELD.remove(id);
        } else if (mode == null && energy < MAX_ENERGY) {
            energy++;
        } else {
            return;
        }
        ENERGY.put(id, energy);
        message(player, Component.translatable("message.superheroes.energia", energy));
    }

    private static void tickUlti(ServerPlayer player) {
        UUID id = player.getUUID();
        int tick = ULTI.get(id);
        boolean interrupted = !canUsePower(player);

        if (interrupted || tick >= ULTI_CHARGE + ULTI_DURATION) {
            ULTI.remove(id);
            // Solo hay cansancio si el rayo llego a salir
            if (tick > ULTI_CHARGE) {
                ENERGY.put(id, 0);
                COOLDOWN.put(id, player.server.getTickCount() + ULTI_COOLDOWN);
                if (player.isAlive()) {
                    player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLINDNESS));
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BLINDNESS, 1));
                }
            }
            return;
        }

        if (tick >= ULTI_CHARGE) {
            if (tick == ULTI_CHARGE) sound(player, SoundEvents.WARDEN_SONIC_BOOM, 0.8F);
            fire(player, BeamMode.ULTI);
            // Destruye por tramos de 2 bloques por tick para evitar tirones
            int step = (tick - ULTI_CHARGE) * 2;
            if (step < RANGE) destroy(player, step, step + 2);
        }
        ULTI.put(id, tick + 1);
    }

    private static void fire(ServerPlayer player, BeamMode mode) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(look.scale(RANGE));
        BlockHitResult block = null;

        // La ulti atraviesa paredes; los demas rayos se detienen en ellas
        if (mode != BeamMode.ULTI) {
            block = level.clip(new ClipContext(
                    start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        }

        boolean damageTick = player.tickCount % 10 == 0;

        if (mode == BeamMode.AMPLIO || mode == BeamMode.ULTI) {
            double length = start.distanceTo(end);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(start, end).inflate(mode.radius + 1),
                    e -> e != player && e.isAlive() && !e.isSpectator())) {
                Vec3 center = target.getBoundingBox().getCenter();
                double t = Math.clamp(center.subtract(start).dot(look), 0.0, length);
                boolean inside = center.distanceTo(start.add(look.scale(t)))
                        <= mode.radius + target.getBbWidth() / 2;
                if (damageTick && inside && (mode == BeamMode.ULTI || player.hasLineOfSight(target))) {
                    damage(player, target, mode, look);
                }
            }
        } else {
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                    level, player, start, end, new AABB(start, end).inflate(1.0),
                    e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());
            if (hit != null && hit.getEntity() instanceof LivingEntity target) {
                end = hit.getLocation();
                if (damageTick) damage(player, target, mode, look);
            } else if (block.getType() != HitResult.Type.MISS) {
                breakGlass(player, level, block.getBlockPos());
            }
        }

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new BeamFxPayload(player.getId(), mode.ordinal(), (float) start.distanceTo(end)));

        if (player.tickCount % 5 == 0) sound(player, SoundEvents.BEACON_AMBIENT, 2.0F);
    }

    private static void damage(ServerPlayer player, LivingEntity target, BeamMode mode, Vec3 look) {
        if (target.hurt(player.damageSources().playerAttack(player),
                // El visor potencia el dano un 50%
                mode.damage * (player.getItemBySlot(EquipmentSlot.HEAD).is(Superheroes.VISOR.get()) ? 1.5F : 1.0F))) {
            target.knockback(mode.knockback, -look.x, -look.z);
            target.hurtMarked = true;
        }
    }

    private static void breakGlass(ServerPlayer player, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES)) {
            tryBreak(player, level, pos, true);
        }
    }

    /** Destruye el cilindro entre las distancias "from" y "to" delante del jugador. */
    private static void destroy(ServerPlayer player, double from, double to) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        Vec3 start = player.getEyePosition();
        double radius = BeamMode.ULTI.radius;
        AABB area = new AABB(start.add(look.scale(from)), start.add(look.scale(to))).inflate(radius);

        for (BlockPos pos : BlockPos.betweenClosed(
                BlockPos.containing(area.minX, area.minY, area.minZ),
                BlockPos.containing(area.maxX, area.maxY, area.maxZ))) {
            Vec3 offset = Vec3.atCenterOf(pos).subtract(start);
            double t = offset.dot(look);
            // Los primeros 3 bloques se respetan para no romper tu propio suelo
            if (t < Math.max(3.0, from) || t > to) continue;
            if (offset.subtract(look.scale(t)).length() > radius) continue;
            tryBreak(player, level, pos.immutable(), false);
        }
    }

    private static void tryBreak(ServerPlayer player, ServerLevel level, BlockPos pos, boolean drops) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()
                || state.getDestroySpeed(level, pos) < 0                     // bedrock
                || state.getBlock().getExplosionResistance() >= 600          // obsidiana y similares
                || state.hasBlockEntity()                                    // cofres, hornos...
                || !player.mayBuild()
                || !level.mayInteract(player, pos)) return;

        // Permite que mods de proteccion cancelen la rotura
        if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled()) return;

        level.destroyBlock(pos, drops, player);
    }

    private static void message(ServerPlayer player, Component text) {
        player.displayClientMessage(text, true);
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float pitch) {
        player.serverLevel().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 1.0F, pitch);
    }
}
