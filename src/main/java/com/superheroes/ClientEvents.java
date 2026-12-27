package com.superheroes;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Superheroes.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientEvents {
    private static final KeyMapping BEAM_KEY = new KeyMapping(
            "key.superheroes.rafaga", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R,
            "key.categories.superheroes");

    private static boolean wasDown;

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(BEAM_KEY);
        NeoForge.EVENT_BUS.addListener(ClientEvents::onClientTick);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().player == null) {
            wasDown = false;
            return;
        }
        boolean down = BEAM_KEY.isDown();
        if (down != wasDown) {
            wasDown = down;
            PacketDistributor.sendToServer(new BeamPayload(down));
        }
    }
}
