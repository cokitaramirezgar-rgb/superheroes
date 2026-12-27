package com.superheroes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Superheroes.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class Renderers {
    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Extras.BODY.get(), context -> new Mirror<>(context, "ojos"));
        event.registerEntityRenderer(Continuum.ECHO.get(), context -> new Mirror<>(context, "eco"));
        event.registerEntityRenderer(Extras.DARK.get(), context -> new Mirror<>(context, "sombra"));
    }

    /** La skin del jugador; si no hay, una de las predeterminadas de Minecraft. */
    private static PlayerSkin skin(Mob entity) {
        var id = ((Owned) entity).owner();
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(id);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(id);
    }

    private static final class Mirror<T extends Mob> extends HumanoidMobRenderer<T, PlayerModel<T>> {
        private final PlayerModel<T> wide;
        private final PlayerModel<T> slim;

        Mirror(EntityRendererProvider.Context context, String overlay) {
            super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
            wide = model;
            slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
            ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(
                    Superheroes.MODID, "textures/entity/" + overlay + ".png");
            // Capa encima de la skin: ojos negros (y sombra para la version oscura)
            addLayer(new RenderLayer<T, PlayerModel<T>>(this) {
                @Override
                public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity,
                                   float limbSwing, float limbAmount, float partial, float age,
                                   float yaw, float pitch) {
                    getParentModel().renderToBuffer(pose,
                            buffers.getBuffer(RenderType.entityTranslucent(texture)), light, OverlayTexture.NO_OVERLAY);
                }
            });
        }

        @Override
        public void render(T entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            model = skin(entity).model() == PlayerSkin.Model.SLIM ? slim : wide;
            super.render(entity, yaw, partial, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(T entity) {
            return skin(entity).texture();
        }
    }
}
