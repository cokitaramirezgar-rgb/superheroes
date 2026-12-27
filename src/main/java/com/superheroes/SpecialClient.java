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
public final class SpecialClient {
    private static final String[] ACTIONS = {"art_cast", "art_menu", "transform"};
    private static final KeyMapping[] KEYS = {
            key("arte", GLFW.GLFW_KEY_U), key("arte_menu", GLFW.GLFW_KEY_Y), key("transformacion", GLFW.GLFW_KEY_O)
    };

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.superheroes." + name, InputConstants.Type.KEYSYM, code,
                "key.categories.superheroes");
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        for (KeyMapping k : KEYS) event.register(k);
        NeoForge.EVENT_BUS.addListener(SpecialClient::onTick);
    }

    private static void onTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().player == null) return;
        for (int i = 0; i < KEYS.length; i++) {
            while (KEYS[i].consumeClick()) PacketDistributor.sendToServer(new ActionPayload(ACTIONS[i], ""));
        }
    }
}
