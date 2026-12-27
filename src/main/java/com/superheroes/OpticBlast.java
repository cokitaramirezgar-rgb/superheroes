package com.superheroes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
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
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Toda la logica de los ataques. Corre solo en el servidor. */
public final class OpticBlast {
    private static final double RANGE = 32.0;
    private static final int ULTI_CHARGE = 20;
    private static final int ULTI_DURATION = 60;
    private static final int BLINDNESS = 20 * 10;

    private static final Map<UUID, BeamMode> HELD = new HashMap<>();
    private static final Map<UUID, Integer> ULTI = new HashMap<>();

    public static boolean isBusy(ServerPlayer player) {
        return HELD.containsKey(player.getUUID()) || ULTI.containsKey(player.getUUID());
    }

    private static Skill skill(BeamMode mode) {
        return switch (mode) {
            case NORMAL -> Skill.OPTIC;
            case POTENTE -> Skill.POTENTE;
            case AMPLIO -> Skill.AMPLIO;
            case ULTI -> Skill.ULTI;
            case PERFORANTE -> Skill.PIERCE;
        };
    }

    /** id 0-4 = BeamMode, id 5 = pulso. */
    public static void onKey(Player sender, int id, boolean down) {
        if (!(sender instanceof ServerPlayer player)) return;
        UUID uuid = player.getUUID();

        if (!down) {
            BeamMode held = HELD.get(uuid);
            if (held != null && held.ordinal() == id) release(player);
            return;
        }
        if (!canUsePower(player) || ULTI.containsKey(uuid) || Special.uncontrolled(player)) return;
        Special.deviate(player);

        if (id == 5) {
            if (Skills.use(player, Skill.PULSE)) pulse(player);
            return;
        }
        BeamMode mode = BeamMode.byId(id);
        if (mode == BeamMode.PERFORANTE) {
            if (Skills.use(player, Skill.PIERCE)) pierce(player);
        } else if (mode == BeamMode.ULTI) {
            if (Skills.ready(player, Skill.ULTI)) {
                release(player);
                ULTI.put(uuid, 0);
                sound(player, SoundEvents.WARDEN_SONIC_CHARGE, 1.0F);
            }
        } else if (Skills.has(player, skill(mode)) && Skills.wait(player, skill(mode)) == 0
                && Skills.energy(player) > 0) {
            release(player);
            HELD.put(uuid, mode);
        } else {
            Skills.ready(player, skill(mode));
        }
    }

    private static void release(ServerPlayer player) {
        BeamMode mode = HELD.remove(player.getUUID());
        if (mode != null) Skills.cooldown(player, skill(mode), skill(mode).cooldown);
    }

    private static boolean canUsePower(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && Zatanna.heroClass(player).equals("project")
                && !player.hasEffect(Extras.POSSESSED);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HELD.remove(event.getEntity().getUUID());
        ULTI.remove(event.getEntity().getUUID());
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();
        if (ULTI.containsKey(id)) {
            tickUlti(player);
            return;
        }
        BeamMode mode = HELD.get(id);
        if (mode == null) return;
        // El coste de la habilidad es por segundo
        int perTick = skill(mode).cost / 20;
        if (!canUsePower(player) || Skills.energy(player) < perTick) {
            release(player);
            return;
        }
        Skills.setEnergy(player, Skills.energy(player) - perTick);
        fire(player, mode);
    }

    private static void tickUlti(ServerPlayer player) {
        UUID id = player.getUUID();
        int tick = ULTI.get(id);
        if (!canUsePower(player) || tick >= ULTI_CHARGE + ULTI_DURATION) {
            ULTI.remove(id);
            if (tick > ULTI_CHARGE && player.isAlive()) {
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLINDNESS));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BLINDNESS, 1));
            }
            return;
        }
        if (tick == ULTI_CHARGE) {
            Skills.setEnergy(player, Skills.energy(player) - Skill.ULTI.cost);
            Skills.cooldown(player, Skill.ULTI, Skill.ULTI.cooldown);
            sound(player, SoundEvents.WARDEN_SONIC_BOOM, 0.8F);
        }
        if (tick >= ULTI_CHARGE) {
            fire(player, BeamMode.ULTI);
            int step = (tick - ULTI_CHARGE) * 2;
            if (step < RANGE) destroy(player, step, step + 2);
        }
        ULTI.put(id, tick + 1);
    }

    private static float power(ServerPlayer player, float base) {
        if (Skills.has(player, Skill.ENFOQUE)) base *= 1.25F;
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(Superheroes.VISOR.get())) base *= 1.5F;
        return base;
    }

    private static void pierce(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = level.clip(new ClipContext(start, start.add(look.scale(RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        var targets = level.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(1.0),
                e -> e != player && e.isAlive() && !e.isSpectator()
                        && e.getBoundingBox().inflate(0.3).clip(start, end).isPresent());
        targets.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(start)));
        float damage = power(player, BeamMode.PERFORANTE.damage);
        for (LivingEntity target : targets) {
            if (target.hurt(player.damageSources().playerAttack(player), damage)) {
                target.knockback(BeamMode.PERFORANTE.knockback, -look.x, -look.z);
                target.hurtMarked = true;
            }
            // Cada enemigo atravesado resta un 15%
            if (!Skills.has(player, Skill.LENTE)) damage *= 0.85F;
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new BeamFxPayload(
                player.getId(), BeamMode.PERFORANTE.ordinal(), (float) start.distanceTo(end)));
        sound(player, SoundEvents.BEACON_DEACTIVATE, 2.0F);
    }

    private static void pulse(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double radius = Skills.has(player, Skill.EXPANSIVO) ? 8.0 : 5.0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(radius),
                e -> e != player && e.isAlive() && e.distanceTo(player) <= radius)) {
            if (target.hurt(player.damageSources().playerAttack(player), power(player, 8.0F))) {
                target.knockback(1.8, player.getX() - target.getX(), player.getZ() - target.getZ());
                target.hurtMarked = true;
            }
        }
        var red = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1, 0.05F, 0.05F), 1.5F);
        for (double r = 1.5; r <= radius; r += 1.5) {
            for (int i = 0; i < 40; i++) {
                double a = Math.PI * 2 * i / 40;
                level.sendParticles(red, player.getX() + Math.cos(a) * r, player.getY() + 0.8,
                        player.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
        }
        sound(player, SoundEvents.WARDEN_SONIC_BOOM, 1.6F);
        // Agachado, el disparo contra el suelo te impulsa
        if (player.isShiftKeyDown() && !player.hasEffect(Extras.INCAPACITY)) {
            Vec3 look = player.getLookAngle();
            player.setDeltaMovement(look.x * 1.4, 1.1, look.z * 1.4);
            player.hurtMarked = true;
            // Durante 6 segundos la caida no hace dano
            Zatanna.tag(player).putLong("salto", player.level().getGameTime() + 120);
        }
    }

    static void fire(ServerPlayer player, BeamMode mode) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(look.scale(RANGE));
        BlockHitResult block = null;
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
            } else if (block.getType() != HitResult.Type.MISS && player.tickCount % 4 == 0) {
                // Optic Blast destruye el bloque que toca
                tryBreak(player, level, block.getBlockPos(), true);
            }
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new BeamFxPayload(player.getId(), mode.ordinal(), (float) start.distanceTo(end)));
        if (player.tickCount % 5 == 0) sound(player, SoundEvents.BEACON_AMBIENT, 2.0F);
    }

    private static void damage(ServerPlayer player, LivingEntity target, BeamMode mode, Vec3 look) {
        if (target.hurt(player.damageSources().playerAttack(player), power(player, mode.damage))) {
            target.knockback(mode.knockback, -look.x, -look.z);
            target.hurtMarked = true;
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

    private static void sound(ServerPlayer player, SoundEvent sound, float pitch) {
        player.serverLevel().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 1.0F, pitch);
    }
}
