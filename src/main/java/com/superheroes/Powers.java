package com.superheroes;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Poderes de Aetherium, Geokinetic, Chronoguard, Technocrat y Siphon. */
public final class Powers {
    private static final class Portal {
        ServerLevel level;
        Vec3 a, b;
        int ticks = 200;
    }
    private static final class Wall {
        ServerLevel level;
        List<BlockPos> blocks = new ArrayList<>();
        int ticks = 160;
    }
    private static final class Grenade {
        ServerPlayer owner;
        ServerLevel level;
        Vec3 at;
        int ticks = 30;
    }
    private static final class Loop {
        final LivingEntity target;
        final Vec3 at;
        int ticks = 100;
        Loop(LivingEntity target, Vec3 at) {
            this.target = target;
            this.at = at;
        }
    }
    private static final List<Loop> LOOPS = new ArrayList<>();
    private static final class Turret {
        ServerPlayer owner;
        ServerLevel level;
        Vec3 at;
        int ticks;
    }
    private static final List<Turret> TURRETS = new ArrayList<>();

    private static void turret(ServerPlayer player, Vec3 at) {
        Turret t = new Turret();
        t.owner = player;
        t.level = player.serverLevel();
        t.at = at;
        t.ticks = Skills.has(player, Skill.MODULAR) ? 800 : 400;
        // Limite de tres torretas por jugador
        while (TURRETS.stream().filter(o -> o.owner == player).count() >= 3) {
            TURRETS.remove(TURRETS.stream().filter(o -> o.owner == player).findFirst().orElseThrow());
        }
        TURRETS.add(t);
    }

    private static final List<Portal> PORTALS = new ArrayList<>();
    private static final List<Wall> WALLS = new ArrayList<>();
    private static final List<Grenade> GRENADES = new ArrayList<>();

    public static boolean handles(ServerPlayer player) {
        return switch (Zatanna.heroClass(player)) {
            case "aetherium", "geokinetic", "chronoguard", "technocrat", "siphon" -> true;
            default -> false;
        };
    }

    /** slot 0 = X, 1 = B, 2 = Z */
    public static void use(ServerPlayer player, int slot) {
        if (slot < 0 || !player.isAlive() || player.isSpectator() || player.hasEffect(Extras.POSSESSED)) return;
        List<Skill> mine = new ArrayList<>();
        for (Skill s : Skill.values()) if (s.hero.equals(Zatanna.heroClass(player))) mine.add(s);
        if (slot >= mine.size()) return;
        Skill skill = mine.get(slot);
        if (!Skills.ready(player, skill)) return;
        // Solo se cobra si el poder tuvo efecto
        if (!activate(player, player.serverLevel(), skill)) {
            Extras.say(player, "Sin objetivo");
            return;
        }
        Skills.setEnergy(player, Skills.energy(player) - skill.cost);
        Skills.cooldown(player, skill, skill.cooldown);
        ClassTraits.used(player);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.EVOKER_CAST_SPELL,
                SoundSource.PLAYERS, 1.0F, 1.2F);
    }

    private static boolean activate(ServerPlayer player, ServerLevel level, Skill skill) {
        LivingEntity target = aimed(player, skill == Skill.DRENAR || skill == Skill.ROBAR || skill == Skill.MIMETISMO ? 6 : 20);
        switch (skill) {
            case LATIGO -> {
                if (target == null) return false;
                line(player, target, ParticleTypes.FLAME);
                hit(player, target, 6);
                Vec3 pull = player.position().subtract(target.position()).normalize().scale(1.2);
                push(target, pull.x, 0.4, pull.z);
            }
            case PORTAL -> {
                if (player.hasEffect(Extras.INCAPACITY)) return false;
                BlockHitResult block = block(player, 40);
                if (block.getType() == HitResult.Type.MISS) return false;
                Portal portal = new Portal();
                portal.level = level;
                Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
                portal.a = player.position().add(look.scale(2));
                portal.b = Vec3.atBottomCenterOf(block.getBlockPos().relative(block.getDirection()));
                PORTALS.add(portal);
            }
            case ESCUDO, CAMPO -> {
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, skill == Skill.CAMPO ? 1 : 0));
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 160, 1));
                burst(level, player.position(), ParticleTypes.ENCHANT, 80);
            }
            case ROCA -> {
                if (target == null) return false;
                line(player, target, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()));
                hit(player, target, 9);
                target.knockback(1.2, -player.getLookAngle().x, -player.getLookAngle().z);
                target.hurtMarked = true;
            }
            case MURO -> {
                Direction facing = player.getDirection();
                BlockPos center = player.blockPosition().relative(facing, 3);
                Wall wall = new Wall();
                wall.level = level;
                for (int side = -2; side <= 2; side++) {
                    for (int up = 0; up < 3; up++) {
                        BlockPos pos = center.relative(facing.getClockWise(), side).above(up);
                        if (level.getBlockState(pos).isAir() && player.mayBuild() && level.mayInteract(player, pos)) {
                            level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), 3);
                            wall.blocks.add(pos);
                        }
                    }
                }
                if (wall.blocks.isEmpty()) return false;
                WALLS.add(wall);
            }
            case SISMO -> {
                if (!player.onGround()) return false;
                for (LivingEntity e : around(player, 7)) {
                    if (!e.onGround()) continue;
                    hit(player, e, 8);
                    push(e, 0, 0.8, 0);
                }
                burst(level, player.position(),
                        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()), 300);
            }
            case DESCARGA -> {
                if (target == null) return false;
                line(player, target, ParticleTypes.ELECTRIC_SPARK);
                hit(player, target, 8);
            }
            case ESTASIS -> {
                List<LivingEntity> targets = around(player, 7);
                if (targets.isEmpty()) return false;
                for (LivingEntity e : targets) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 6));
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 2));
                    burst(level, e.position(), ParticleTypes.END_ROD, 15);
                }
            }
            case DARDO -> {
                if (target == null) return false;
                line(player, target, ParticleTypes.CRIT);
                hit(player, target, 5);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 3));
            }
            case GRANADA -> {
                Grenade grenade = new Grenade();
                grenade.owner = player;
                grenade.level = level;
                grenade.at = target != null ? target.position() : block(player, 24).getLocation();
                GRENADES.add(grenade);
            }
            case GANCHO -> {
                if (player.hasEffect(Extras.INCAPACITY)) return false;
                BlockHitResult block = block(player, 32);
                if (block.getType() == HitResult.Type.MISS) return false;
                Vec3 pull = block.getLocation().subtract(player.position());
                Vec3 speed = pull.normalize().scale(Math.min(2.5, 0.5 + pull.length() * 0.08));
                push(player, speed.x, speed.y + 0.3, speed.z);
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60));
            }
            case DRENAR -> {
                if (target == null) return false;
                line(player, target, ParticleTypes.DAMAGE_INDICATOR);
                hit(player, target, 6);
                player.heal(Skills.has(player, Skill.TOQUE) ? 6 : 4);
                if (Skills.has(player, Skill.REGISTRO)) ClassTraits.record(player, target);
            }
            case ROBAR -> {
                if (target == null) return false;
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 400,
                        target.getMaxHealth() > 30 ? 1 : 0));
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 400,
                        Math.min(4, (int) (target.getMaxHealth() / 20))));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
                line(player, target, ParticleTypes.WITCH);
            }
            case MIMETISMO -> {
                if (target == null) return false;
                // Copia los rasgos y efectos activos del objetivo
                for (MobEffectInstance effect : target.getActiveEffects()) {
                    if (effect.getEffect().value().isBeneficial()) player.addEffect(new MobEffectInstance(effect));
                }
                if (target.fireImmune()) player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600));
                if (target.canBreatheUnderwater()) player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 600));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 1));
                player.addEffect(new MobEffectInstance(MobEffects.JUMP, 600, 1));
                line(player, target, ParticleTypes.WITCH);
            }
            case BRECHA -> {
                return Continuum.shortRift(player);
            }
            case BUCLE -> {
                if (target == null) return false;
                LOOPS.add(new Loop(target, target.position()));
                line(player, target, ParticleTypes.END_ROD);
            }
            case DETENCION -> {
                var mobs = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                        player.getBoundingBox().inflate(16), m -> m.isAlive() && !m.isNoAi());
                if (mobs.isEmpty()) return false;
                mobs.forEach(m -> Continuum.freeze(m, 160));
                burst(level, player.position(), ParticleTypes.END_ROD, 200);
            }
            case SALTO -> {
                if (player.hasEffect(Extras.INCAPACITY)) return false;
                Vec3 look = player.getLookAngle();
                // Busca el hueco libre mas lejano, hasta 10 bloques
                for (double d = 10; d >= 2; d--) {
                    Vec3 move = look.scale(d);
                    if (level.noCollision(player, player.getBoundingBox().move(move))) {
                        Vec3 to = player.position().add(move);
                        player.teleportTo(to.x, to.y, to.z);
                        player.fallDistance = 0;
                        return true;
                    }
                }
                return false;
            }
            case ACELERON -> {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 2));
                player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 200, 1));
            }
            case REBOBINADO -> {
                return Continuum.revert(player);
            }
            case CORAZA -> {
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 400, 2));
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 0));
                burst(level, player.position(),
                        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), 100);
            }
            case AGARRE -> {
                var targets = around(player, 9).stream().filter(LivingEntity::onGround).toList();
                if (targets.isEmpty()) return false;
                for (LivingEntity e : targets) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 9));
                    push(e, 0, 0, 0);
                    burst(level, e.position(),
                            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()), 30);
                }
            }
            case TERREMOTO -> {
                if (!player.onGround()) return false;
                for (LivingEntity e : around(player, 16)) {
                    if (!e.onGround()) continue;
                    hit(player, e, 14);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 2));
                    push(e, 0, 0.9, 0);
                }
                for (int r = 3; r <= 15; r += 3) {
                    for (int i = 0; i < 36; i++) {
                        double a = Math.PI * 2 * i / 36;
                        level.sendParticles(ParticleTypes.EXPLOSION, player.getX() + Math.cos(a) * r,
                                player.getY() + 0.2, player.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
                    }
                }
            }
            case PROPULSOR -> {
                if (player.hasEffect(Extras.INCAPACITY)) return false;
                Vec3 look = player.getLookAngle().scale(1.6);
                push(player, look.x, look.y + 0.4, look.z);
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40));
                burst(level, player.position(), ParticleTypes.FLAME, 30);
            }
            case TORRETA -> turret(player, player.position().add(0, 1.2, 0));
            case SOBRECARGA -> {
                for (int i = 0; i < 3; i++) {
                    double a = Math.PI * 2 * i / 3;
                    turret(player, player.position().add(Math.cos(a) * 2, 1.2, Math.sin(a) * 2));
                }
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 1));
            }
            case ESTALLIDO -> {
                int charge = Zatanna.tag(player).getInt("carga");
                if (charge <= 0) return false;
                for (LivingEntity e : around(player, 6)) hit(player, e, 4 + charge / 5.0F);
                Zatanna.tag(player).putInt("carga", 0);
                burst(level, player.position(), ParticleTypes.EXPLOSION, 20);
            }
            case REPARTIR -> {
                if (target == null) return false;
                line(player, target, ParticleTypes.HEART);
                hit(player, target, 8);
                for (var ally : level.players()) {
                    if (ally.distanceTo(player) <= 10) ally.heal(6);
                }
            }
            case ASIMILAR -> {
                return ClassTraits.assimilate(player);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static BlockHitResult block(ServerPlayer player, double range) {
        Vec3 start = player.getEyePosition();
        return player.level().clip(new ClipContext(start, start.add(player.getLookAngle().scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    }

    private static LivingEntity aimed(ServerPlayer player, double range) {
        Vec3 start = player.getEyePosition();
        Vec3 end = block(player, range).getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player.level(), player, start, end,
                new AABB(start, end).inflate(1),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    private static List<LivingEntity> around(ServerPlayer player, double radius) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
                e -> e != player && e.isAlive() && e.distanceTo(player) <= radius);
    }

    private static void hit(ServerPlayer player, LivingEntity target, float damage) {
        target.hurt(player.damageSources().playerAttack(player), damage * ClassTraits.power(player));
    }

    private static void push(LivingEntity e, double x, double y, double z) {
        e.setDeltaMovement(x, y, z);
        e.hurtMarked = true;
    }

    private static void line(ServerPlayer player, LivingEntity target, ParticleOptions type) {
        Vec3 from = player.getEyePosition().add(0, -0.3, 0);
        Vec3 step = target.getBoundingBox().getCenter().subtract(from);
        for (int i = 1; i < 30; i++) {
            Vec3 p = from.add(step.scale(i / 30.0));
            player.serverLevel().sendParticles(type, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }

    private static void burst(ServerLevel level, Vec3 p, ParticleOptions type, int count) {
        level.sendParticles(type, p.x, p.y + 0.5, p.z, count, 1.0, 0.5, 1.0, 0.05);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        PORTALS.removeIf(portal -> {
            ring(portal.level, portal.a);
            ring(portal.level, portal.b);
            travel(portal.level, portal.a, portal.b);
            travel(portal.level, portal.b, portal.a);
            return --portal.ticks <= 0;
        });
        LOOPS.removeIf(loop -> {
            if (!loop.target.isAlive()) return true;
            if (loop.ticks % 20 == 0) {
                loop.target.teleportTo(loop.at.x, loop.at.y, loop.at.z);
                burst((ServerLevel) loop.target.level(), loop.at, ParticleTypes.REVERSE_PORTAL, 20);
            }
            return --loop.ticks <= 0;
        });
        TURRETS.removeIf(t -> {
            if (t.ticks % 4 == 0) t.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, t.at.x, t.at.y, t.at.z, 4, 0.2, 0.2, 0.2, 0);
            if (t.ticks % 20 == 0) {
                var enemies = t.level.getEntitiesOfClass(LivingEntity.class, new AABB(t.at, t.at).inflate(10),
                        e -> e instanceof net.minecraft.world.entity.monster.Enemy && e.isAlive());
                if (!enemies.isEmpty()) {
                    LivingEntity e = enemies.get(0);
                    Vec3 step = e.getBoundingBox().getCenter().subtract(t.at);
                    for (int i = 1; i < 20; i++) {
                        Vec3 p = t.at.add(step.scale(i / 20.0));
                        t.level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                    }
                    e.hurt(t.owner.damageSources().indirectMagic(t.owner, t.owner), 4.0F);
                }
            }
            return --t.ticks <= 0 || t.owner.hasDisconnected() || t.owner.level() != t.level;
        });
        WALLS.removeIf(wall -> {
            if (--wall.ticks > 0) return false;
            remove(wall);
            return true;
        });
        GRENADES.removeIf(g -> {
            g.level.sendParticles(ParticleTypes.SMOKE, g.at.x, g.at.y + 0.3, g.at.z, 3, 0.1, 0.1, 0.1, 0);
            if (--g.ticks > 0) return false;
            // Dana entidades pero no rompe bloques
            g.level.explode(g.owner, g.at.x, g.at.y + 0.3, g.at.z, 2.5F, Level.ExplosionInteraction.NONE);
            return true;
        });
    }

    private static void ring(ServerLevel level, Vec3 center) {
        for (int i = 0; i < 6; i++) {
            double a = level.getGameTime() * 0.3 + Math.PI * 2 * i / 6;
            level.sendParticles(ParticleTypes.FLAME, center.x + Math.cos(a), center.y + 1 + Math.sin(a),
                    center.z, 1, 0, 0, 0, 0);
        }
    }

    private static void travel(ServerLevel level, Vec3 from, Vec3 to) {
        long now = level.getGameTime();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(from, from).inflate(0.8, 1.2, 0.8))) {
            // Pausa para no rebotar entre los dos extremos
            if (e.getPersistentData().getLong("sh_portal") > now) continue;
            e.getPersistentData().putLong("sh_portal", now + 40);
            e.teleportTo(to.x, to.y, to.z);
            e.fallDistance = 0;
        }
    }

    private static void remove(Wall wall) {
        for (BlockPos pos : wall.blocks) {
            if (wall.level.getBlockState(pos).is(Blocks.COBBLESTONE)) wall.level.removeBlock(pos, false);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        WALLS.forEach(Powers::remove);
        WALLS.clear();
        PORTALS.clear();
        GRENADES.clear();
        LOOPS.clear();
        TURRETS.clear();
    }
}
