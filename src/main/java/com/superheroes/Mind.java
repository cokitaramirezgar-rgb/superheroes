package com.superheroes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.commands.Commands;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** La dimension mental y el combate contra la version oscura. */
public final class Mind {
    private static final ResourceKey<Level> MIND = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(Superheroes.MODID, "mente"));

    private record Session(DarkSelf boss, MindBody body) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    public static boolean inMind(ServerPlayer player) {
        return player.level().dimension() == MIND;
    }

    public static void enter(ServerPlayer player) {
        ServerLevel mind = player.server.getLevel(MIND);
        if (mind == null) return;

        if (inMind(player)) return;
        CompoundTag tag = Zatanna.tag(player);
        tag.remove("gano");
        tag.putString("dim", player.level().dimension().location().toString());
        tag.putDouble("x", player.getX());
        tag.putDouble("y", player.getY());
        tag.putDouble("z", player.getZ());
        tag.putFloat("vida", player.getHealth());

        MindBody body = Extras.BODY.get().create(player.level());
        body.moveTo(player.getX(), player.getY() + 0.6, player.getZ(), player.getYRot(), 0);
        body.setOwner(player.getUUID());
        player.level().addFreshEntity(body);

        // Cada jugador tiene su propia arena
        int x = Math.floorMod(player.getUUID().hashCode(), 1000) * 200;
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                mind.setBlock(new BlockPos(x + dx, 63, dz), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
            }
        }
        player.teleportTo(mind, x + 0.5, 64, -6.5, 0, 0);
        player.setHealth(player.getMaxHealth());

        DarkSelf boss = Extras.DARK.get().create(mind);
        boss.moveTo(x + 0.5, 64, 6.5, 180, 0);
        boss.setOwner(player.getUUID(), player.getGameProfile().getName());
        mind.addFreshEntity(boss);
        SESSIONS.put(player.getUUID(), new Session(boss, body));
        Extras.say(player, "Derrota a tu versión oscura");
    }

    /** /ladooscuro : repite el combate cuando quieras. */
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ladooscuro").requires(s -> s.hasPermission(2))
                .executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    if (inMind(player) || player.hasEffect(Extras.POSSESSED)) return 0;
                    enter(player);
                    return 1;
                }));
    }

    public static void returnPlayer(ServerPlayer player) {
        CompoundTag tag = Zatanna.tag(player);
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString("dim"));
        ServerLevel level = dim == null ? null
                : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (level == null) level = player.server.overworld();
        player.teleportTo(level, tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"),
                player.getYRot(), 0);
        player.setHealth(Math.max(2.0F, tag.getFloat("vida")));
        player.fallDistance = 0;
        cleanUp(player.getUUID());
    }

    public static void cleanUp(UUID id) {
        Session session = SESSIONS.remove(id);
        if (session != null) {
            session.boss().discard();
            session.body().discard();
        }
    }

    public static void won(DarkSelf boss) {
        SESSIONS.forEach((id, session) -> {
            if (session.boss() == boss) {
                ServerPlayer player = boss.getServer().getPlayerList().getPlayer(id);
                if (player != null) {
                    Zatanna.tag(player).putBoolean("domada", true);
                    Zatanna.tag(player).putBoolean("gano", true);
                }
            }
        });
        // El regreso ocurre en el siguiente tick (ver "tick")
    }

    public static void lost(ServerPlayer player) {
        returnPlayer(player);
        player.addEffect(new MobEffectInstance(Extras.POSSESSED, 20 * 30));
        Extras.say(player, "Has perdido el control...");
    }

    public static void tick(ServerPlayer player) {
        if (!inMind(player)) return;
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            returnPlayer(player);
        } else if (player.getY() < 40) {
            lost(player);
        } else if (!session.boss().isAlive()) {
            // Si el jefe desaparece sin ser derrotado (modo pacifico) solo regresas
            boolean won = Zatanna.tag(player).getBoolean("gano");
            returnPlayer(player);
            if (won) Extras.say(player, "Ahora dominas mejor tu poder oscuro");
        }
    }
}
