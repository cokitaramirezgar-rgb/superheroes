package com.superheroes;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Guarda los rayos activos y los dibuja. Solo cliente. */
public final class ClientBeams {
    private record Beam(BeamMode mode, float length, long time) {}

    private static final Map<Integer, Beam> BEAMS = new HashMap<>();

    public static void receive(BeamFxPayload payload) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        BEAMS.put(payload.entityId(),
                new Beam(BeamMode.byId(payload.mode()), payload.length(), level.getGameTime()));
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) {
            BEAMS.clear();
            return;
        }
        // Un rayo que deja de actualizarse desaparece solo
        BEAMS.values().removeIf(b -> Math.abs(mc.level.getGameTime() - b.time()) > (b.mode() == BeamMode.PERFORANTE ? 8 : 3));
        if (BEAMS.isEmpty()) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());

        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f matrix = pose.last().pose();

        BEAMS.forEach((id, beam) -> {
            Entity entity = mc.level.getEntity(id);
            if (entity == null) return;
            Vec3 look = entity.getViewVector(partial);
            Vec3 eyes = entity.getEyePosition(partial).add(0, -0.12, 0);
            float r = beam.mode().radius;
            // Nucleo claro y halo rojo
            draw(out, matrix, eyes, look, beam.length(), r * 0.4F, 255, 180, 170, 255);
            draw(out, matrix, eyes, look, beam.length(), r, 255, 20, 20, 90);
        });

        pose.popPose();
        buffers.endBatch(RenderType.debugQuads());
    }

    /** Un tubo de 8 lados que nace fino en los ojos y se ensancha. */
    private static void draw(VertexConsumer out, Matrix4f matrix, Vec3 eyes, Vec3 look,
                             double length, float radius, int red, int green, int blue, int alpha) {
        double near = Math.min(0.6, length);
        double wide = Math.min(Math.max(near, radius * 2.0), length);
        Vec3 helper = Math.abs(look.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 side = look.cross(helper).normalize();
        Vec3 up = side.cross(look).normalize();

        double[] dist = {near, wide, length};
        double[] size = {Math.min(radius, 0.05F), radius, radius};

        for (int part = 0; part < 2; part++) {
            Vec3 a = eyes.add(look.scale(dist[part]));
            Vec3 b = eyes.add(look.scale(dist[part + 1]));
            for (int i = 0; i < 8; i++) {
                double a1 = Math.PI * 2 * i / 8;
                double a2 = Math.PI * 2 * (i + 1) / 8;
                Vec3 d1 = side.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
                Vec3 d2 = side.scale(Math.cos(a2)).add(up.scale(Math.sin(a2)));
                for (Vec3 v : new Vec3[] {
                        a.add(d1.scale(size[part])), a.add(d2.scale(size[part])),
                        b.add(d2.scale(size[part + 1])), b.add(d1.scale(size[part + 1]))}) {
                    out.addVertex(matrix, (float) v.x, (float) v.y, (float) v.z)
                            .setColor(red, green, blue, alpha);
                }
            }
        }
    }
}
