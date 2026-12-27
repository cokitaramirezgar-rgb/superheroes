package com.superheroes;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

/** Que hace cada hechizo. Devuelve los puntos de maestria ganados (0 = sin efecto). */
public final class SpellEffects {
    private static final double RANGE = 16.0;
    private static final double RADIUS = 5.0;
    private static final DustParticleOptions PURPLE =
            new DustParticleOptions(new Vector3f(0.65F, 0.25F, 1.0F), 1.2F);

    private static final class Barrier {
        ServerLevel level;
        Vec3 center;
        int ticks;
        Set<Entity> inside = new HashSet<>();
    }

    private static final List<Barrier> BARRIERS = new ArrayList<>();

    public static int cast(ServerPlayer player, Spell spell, boolean boost) {
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.0F, 1.3F);
        particles(level, player.position().add(0, 1, 0), PURPLE, 25);
        return switch (spell) {
            case ERIF -> fire(player, level, boost);
            case LAEH -> heal(player, level, boost ? 16.0F : 8.0F);
            case REIRRAB -> barrier(player, level, boost ? 20 * 30 : 20 * 15);
            case TROPELET -> teleport(player, level, boost ? 48 : 24);
            case TLOB -> bolt(player, level, boost ? 18.0F : 9.0F);
            case NIAR -> barrage(player, level, boost ? 10 : 5);
            case MOOB -> explosion(player, level, boost ? 6.0 : 4.0);
            case TIBBAR -> transmute(player, level, boost ? 20 * 16 : 20 * 8);
            case ETATIVEL -> telekinesis(player, level, boost ? 2.4 : 1.6);
        };
    }

    private static BlockHitResult lookedBlock(ServerPlayer player, double range) {
        Vec3 start = player.getEyePosition();
        return player.level().clip(new ClipContext(start, start.add(player.getLookAngle().scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    }

    private static LivingEntity lookedEntity(ServerPlayer player) {
        Vec3 start = player.getEyePosition();
        Vec3 end = lookedBlock(player, RANGE).getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player.level(), player, start, end,
                new AABB(start, end).inflate(1.0),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    private static int fire(ServerPlayer player, ServerLevel level, boolean boost) {
        // Magia oscura (de la version G2): con poca vida pierde el control y el fuego se vuelve azul
        boolean dark = boost || Extras.dark(player);
        ParticleOptions flame = dark ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME;

        LivingEntity target = lookedEntity(player);
        if (target != null) {
            particles(level, target.position().add(0, 1, 0), flame, 40);
            boolean hurt = target.hurt(player.damageSources().indirectMagic(player, player), dark ? 12.0F : 5.0F);
            target.igniteForSeconds(dark ? 8 : 5);
            return hurt ? 1 : 0;
        }

        BlockHitResult hit = lookedBlock(player, RANGE);
        if (hit.getType() == HitResult.Type.MISS) return 0;
        BlockPos pos = hit.getBlockPos();
        if (!(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)
                || !level.mayInteract(player, pos)) return 0;

        BlockState state = level.getBlockState(pos);
        if (state.getValue(AbstractFurnaceBlock.LIT)) return 0;

        // Alcanza para 4 objetos: el ahumador y el alto horno van al doble de velocidad
        boolean fast = furnace instanceof SmokerBlockEntity || furnace instanceof BlastFurnaceBlockEntity;
        CompoundTag tag = furnace.saveWithoutMetadata(level.registryAccess());
        tag.putInt("BurnTime", (fast ? 400 : 800) + 1);
        furnace.loadWithComponents(tag, level.registryAccess());
        furnace.setChanged();
        level.setBlock(pos, state.setValue(AbstractFurnaceBlock.LIT, true), 3);
        particles(level, Vec3.atCenterOf(pos), flame, 20);
        return 1;
    }

    private static int heal(ServerPlayer player, ServerLevel level, float amount) {
        LivingEntity target = lookedEntity(player);
        if (target == null) target = player;
        // El metal no se cura con magia
        if (target instanceof IronGolem) return 0;

        particles(level, target.position().add(0, 1, 0), ParticleTypes.HEART, 8);

        if (target instanceof ZombieVillager zombie) {
            if (zombie.isConverting()) return 0;
            // Usa la misma sanacion del juego: debilidad + manzana dorada
            zombie.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
            ItemStack held = player.getMainHandItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE));
            zombie.mobInteract(player, InteractionHand.MAIN_HAND);
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            return 3;
        }
        if (target.isInvertedHealAndHarm()) {
            return target.hurt(player.damageSources().indirectMagic(player, player), amount) ? 1 : 0;
        }
        if (target instanceof Enemy || target.getHealth() >= target.getMaxHealth()) return 0;
        target.heal(amount);
        return 1;
    }

    private static int barrier(ServerPlayer player, ServerLevel level, int duration) {
        Barrier barrier = new Barrier();
        barrier.level = level;
        barrier.ticks = duration;
        barrier.center = player.position();
        // Lo que ya esta dentro puede quedarse y salir
        barrier.inside.addAll(level.getEntities((Entity) null,
                new AABB(barrier.center, barrier.center).inflate(RADIUS),
                e -> e.position().distanceTo(barrier.center) <= RADIUS));
        BARRIERS.add(barrier);

        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 10, 1));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 20 * 10));
        // Solo da maestria si habia alguien de quien protegerse
        boolean danger = !level.getEntitiesOfClass(LivingEntity.class,
                new AABB(barrier.center, barrier.center).inflate(16), e -> e instanceof Enemy).isEmpty();
        return danger ? 1 : 0;
    }

    private static int teleport(ServerPlayer player, ServerLevel level, int range) {
        if (player.hasEffect(Extras.INCAPACITY)) return 0;
        BlockHitResult hit = lookedBlock(player, range);
        Vec3 spot = hit.getLocation();
        if (hit.getType() != HitResult.Type.MISS) {
            spot = Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()));
        }
        AABB box = player.getBoundingBox().move(spot.subtract(player.position()));
        if (!level.noCollision(player, box)) return 0;
        boolean far = player.position().distanceTo(spot) > 8;
        player.teleportTo(spot.x, spot.y, spot.z);
        player.fallDistance = 0;
        particles(level, spot.add(0, 1, 0), PURPLE, 25);
        return far ? 1 : 0;
    }

    private static final class Volley {
        ServerPlayer caster;
        List<LivingEntity> targets;
        int shots, age;
    }
    private static final class Pot {
        Mob mob;
        ItemEntity item;
        int ticks;
        boolean noAi, silent, invulnerable;
    }
    private static final List<Volley> VOLLEYS = new ArrayList<>();
    private static final List<Pot> POTS = new ArrayList<>();

    private static void line(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 step = to.subtract(from);
        int points = (int) (step.length() * 3);
        for (int i = 1; i < points; i++) {
            Vec3 p = from.add(step.scale((double) i / points));
            level.sendParticles(PURPLE, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }

    private static boolean magicHit(ServerPlayer player, LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        return target.hurt(player.damageSources().indirectMagic(player, player), damage);
    }

    private static int bolt(ServerPlayer player, ServerLevel level, float damage) {
        LivingEntity target = lookedEntity(player);
        Vec3 end = target == null ? lookedBlock(player, RANGE).getLocation() : target.getBoundingBox().getCenter();
        line(level, player.getEyePosition().add(0, -0.3, 0), end);
        return target != null && magicHit(player, target, damage) ? 1 : 0;
    }

    private static int barrage(ServerPlayer player, ServerLevel level, int shots) {
        Vec3 look = player.getLookAngle();
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(RANGE),
                e -> e instanceof Enemy && e.isAlive() && player.hasLineOfSight(e)
                        && e.position().subtract(player.position()).normalize().dot(look) > 0.5);
        if (targets.isEmpty()) return 0;
        Volley volley = new Volley();
        volley.caster = player;
        volley.targets = targets;
        volley.shots = shots;
        VOLLEYS.add(volley);
        return 1;
    }

    private static int explosion(ServerPlayer player, ServerLevel level, double radius) {
        LivingEntity aimed = lookedEntity(player);
        Vec3 center = aimed != null ? aimed.position() : lookedBlock(player, RANGE).getLocation();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y + 0.5, center.z, 1, 0, 0, 0, 0);
        level.playSound(null, BlockPos.containing(center), SoundEvents.ILLUSIONER_CAST_SPELL,
                SoundSource.PLAYERS, 1.5F, 0.6F);
        int hits = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(radius), e -> e != player && e.isAlive())) {
            if (magicHit(player, target, 10.0F)) hits++;
            Vec3 away = center.subtract(target.position());
            target.knockback(1.5, away.x, away.z);
            target.hurtMarked = true;
        }
        return hits > 0 ? 1 : 0;
    }

    private static int transmute(ServerPlayer player, ServerLevel level, int ticks) {
        if (!(lookedEntity(player) instanceof Mob mob) || !(mob instanceof Enemy)
                || mob.getPersistentData().getBoolean("sh_maceta")) return 0;
        // Los enemigos poderosos solo se ralentizan
        if (mob.getMaxHealth() > 40) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 2));
            return 1;
        }
        Pot pot = new Pot();
        pot.mob = mob;
        pot.ticks = ticks;
        pot.noAi = mob.isNoAi();
        pot.silent = mob.isSilent();
        pot.invulnerable = mob.isInvulnerable();
        pot.item = new ItemEntity(level, mob.getX(), mob.getY() + 0.2, mob.getZ(),
                new ItemStack(Items.FLOWER_POT), 0, 0, 0);
        pot.item.setNeverPickUp();
        level.addFreshEntity(pot.item);
        mob.getPersistentData().putBoolean("sh_maceta", true);
        mob.setNoAi(true);
        mob.setSilent(true);
        mob.setInvulnerable(true);
        mob.setInvisible(true);
        POTS.add(pot);
        return 1;
    }

    private static void restore(Pot pot) {
        pot.mob.setNoAi(pot.noAi);
        pot.mob.setSilent(pot.silent);
        pot.mob.setInvulnerable(pot.invulnerable);
        pot.mob.setInvisible(false);
        pot.mob.getPersistentData().remove("sh_maceta");
        pot.item.discard();
    }

    private static int telekinesis(ServerPlayer player, ServerLevel level, double force) {
        LivingEntity target = lookedEntity(player);
        if (target == null) return 0;
        particles(level, target.position().add(0, 1, 0), PURPLE, 30);
        magicHit(player, target, 4.0F);
        Vec3 look = player.getLookAngle();
        target.setDeltaMovement(look.x * force, 0.8, look.z * force);
        target.hurtMarked = true;
        return 1;
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        VOLLEYS.removeIf(v -> {
            if (v.age++ % 4 != 0) return false;
            v.targets.removeIf(t -> !t.isAlive());
            if (v.targets.isEmpty() || !v.caster.isAlive()) return true;
            LivingEntity target = v.targets.get(v.shots % v.targets.size());
            line(v.caster.serverLevel(), v.caster.getEyePosition(), target.getBoundingBox().getCenter());
            magicHit(v.caster, target, 4.0F);
            return --v.shots <= 0;
        });
        POTS.removeIf(pot -> {
            if (--pot.ticks > 0 && pot.mob.isAlive()) return false;
            restore(pot);
            return true;
        });
        BARRIERS.removeIf(barrier -> {
            tick(barrier);
            return --barrier.ticks <= 0;
        });
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        BARRIERS.clear();
        VOLLEYS.clear();
        POTS.forEach(SpellEffects::restore);
        POTS.clear();
    }

    private static void tick(Barrier b) {
        AABB area = new AABB(b.center, b.center).inflate(RADIUS + 4);
        for (Entity entity : b.level.getEntities((Entity) null, area,
                e -> e instanceof LivingEntity || e instanceof Projectile)) {
            double distance = entity.position().distanceTo(b.center);
            if (entity instanceof Projectile shot) {
                if (shot.getOwner() != null && b.inside.contains(shot.getOwner())) continue;
                Vec3 next = shot.position().add(shot.getDeltaMovement());
                if (!b.inside.contains(shot) && next.distanceTo(b.center) <= RADIUS) shot.discard();
            } else if (b.inside.contains(entity)) {
                if (distance > RADIUS) b.inside.remove(entity);
            } else if (distance <= RADIUS) {
                Vec3 out = entity.position().subtract(b.center).normalize();
                Vec3 spot = b.center.add(out.scale(RADIUS + 0.5));
                entity.teleportTo(spot.x, spot.y, spot.z);
                entity.setDeltaMovement(out.scale(0.3));
                entity.hurtMarked = true;
            }
        }

        if (b.ticks % 5 == 0) {
            // Puntos repartidos sobre la esfera
            for (int i = 0; i < 120; i++) {
                double y = 1 - 2 * (i + 0.5) / 120;
                double r = Math.sqrt(1 - y * y);
                double angle = i * 2.39996;
                Vec3 p = b.center.add(Math.cos(angle) * r * RADIUS, y * RADIUS, Math.sin(angle) * r * RADIUS);
                b.level.sendParticles(PURPLE, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
        }
    }

    private static void particles(ServerLevel level, Vec3 p, ParticleOptions type, int count) {
        level.sendParticles(type, p.x, p.y, p.z, count, 0.4, 0.6, 0.4, 0.02);
    }
}
