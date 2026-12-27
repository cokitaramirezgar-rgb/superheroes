package com.superheroes;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

/** Toda la logica de la rafaga. Corre solo en el servidor. */
public final class OpticBlast {
    // Ajusta estos numeros para balancear el poder
    private static final double RANGE = 32.0;
    private static final float DAMAGE = 6.0F;      // 3 corazones, cada medio segundo
    private static final double KNOCKBACK = 1.0;
    private static final int MAX_ENERGY = 100;     // 100 ticks = 5 segundos seguidos

    private static final Set<UUID> FIRING = new HashSet<>();
    private static final Map<UUID, Integer> ENERGY = new HashMap<>();
    private static final DustParticleOptions RED =
            new DustParticleOptions(new Vector3f(1.0F, 0.05F, 0.05F), 1.0F);

    public static void setFiring(Player player, boolean firing) {
        if (firing) FIRING.add(player.getUUID());
        else FIRING.remove(player.getUUID());
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        FIRING.remove(id);
        ENERGY.remove(id);
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        UUID id = player.getUUID();
        int energy = ENERGY.getOrDefault(id, MAX_ENERGY);
        boolean canFire = FIRING.contains(id)
                && energy > 0
                && player.isAlive()
                && !player.isSpectator()
                && player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Superheroes.VISOR.get());

        if (canFire) {
            fire(player);
            energy--;
            // Si se agota, hay que soltar la tecla antes de volver a disparar
            if (energy == 0) FIRING.remove(id);
        } else if (!FIRING.contains(id) && energy < MAX_ENERGY) {
            energy++;
        } else {
            return;
        }
        ENERGY.put(id, energy);
        player.displayClientMessage(Component.translatable("message.superheroes.energia", energy), true);
    }

    private static void fire(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(look.scale(RANGE));

        BlockHitResult block = level.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();

        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                level, player, start, end, new AABB(start, end).inflate(1.0),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());

        if (hit != null && hit.getEntity() instanceof LivingEntity target) {
            end = hit.getLocation();
            if (player.tickCount % 10 == 0
                    && target.hurt(player.damageSources().playerAttack(player), DAMAGE)) {
                target.knockback(KNOCKBACK, -look.x, -look.z);
                target.hurtMarked = true;
            }
        } else if (block.getType() != HitResult.Type.MISS) {
            breakGlass(player, level, block.getBlockPos());
        }

        // El rayo empieza un poco adelante para no tapar la camara
        double length = start.distanceTo(end);
        for (double d = 1.0; d < length; d += 0.4) {
            Vec3 p = start.add(look.scale(d));
            level.sendParticles(RED, p.x, p.y - 0.1, p.z, 1, 0, 0, 0, 0);
        }

        if (player.tickCount % 5 == 0) {
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_AMBIENT,
                    SoundSource.PLAYERS, 1.0F, 2.0F);
        }
    }

    private static void breakGlass(ServerPlayer player, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        boolean glass = state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES);
        // Respeta modo aventura y proteccion del spawn
        if (glass && player.mayBuild() && level.mayInteract(player, pos)) {
            level.destroyBlock(pos, true, player);
        }
    }
}
