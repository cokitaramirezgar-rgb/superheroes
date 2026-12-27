package com.superheroes;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Teclas del amuleto y su dibujo sobre el pecho. */
@EventBusSubscriber(modid = Superheroes.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AmuletClient {
    private static final KeyMapping USE = new KeyMapping("key.superheroes.gema",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.superheroes");
    private static final KeyMapping MODE = new KeyMapping("key.superheroes.gema_modo",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.superheroes");

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(USE);
        event.register(MODE);
        NeoForge.EVENT_BUS.addListener(AmuletClient::onTick);
    }

    private static void onTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().player == null) return;
        while (USE.consumeClick()) PacketDistributor.sendToServer(new ActionPayload("gem", "use"));
        while (MODE.consumeClick()) PacketDistributor.sendToServer(new ActionPayload("gem", "mode"));
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model model : event.getSkins()) {
            EntityRenderer<?> renderer = event.getSkin(model);
            if (renderer instanceof PlayerRenderer player) player.addLayer(new Amulet(player));
        }
    }

    private static final class Amulet
            extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Amulet(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbAmount, float partial, float age, float yaw, float pitch) {
            ItemStack stack = player.getItemBySlot(EquipmentSlot.CHEST);
            if (!stack.is(Continuum.GEM.get()) || player.isInvisible()) return;
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            pose.translate(0.0, 0.22, -0.17);
            pose.scale(0.4F, -0.4F, -0.4F);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light,
                    OverlayTexture.NO_OVERLAY, pose, buffers, player.level(), player.getId());
            pose.popPose();
        }
    }
}
