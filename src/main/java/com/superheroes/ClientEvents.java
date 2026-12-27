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
    // Indices 0-4 = BeamMode, 5 = pulso
    private static final KeyMapping[] KEYS = {
            key("rafaga", GLFW.GLFW_KEY_X),
            key("potente", GLFW.GLFW_KEY_G),
            key("amplio", GLFW.GLFW_KEY_V),
            key("ulti", GLFW.GLFW_KEY_R),
            key("perforante", GLFW.GLFW_KEY_B),
            key("pulso", GLFW.GLFW_KEY_Z)
    };
    private static final boolean[] WAS_DOWN = new boolean[KEYS.length];

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.superheroes." + name, InputConstants.Type.KEYSYM, code,
                "key.categories.superheroes");
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        for (KeyMapping key : KEYS) event.register(key);
        NeoForge.EVENT_BUS.addListener(ClientEvents::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientBeams::render);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        boolean inGame = Minecraft.getInstance().player != null;
        for (int i = 0; i < KEYS.length; i++) {
            boolean down = inGame && KEYS[i].isDown();
            if (down != WAS_DOWN[i]) {
                WAS_DOWN[i] = down;
                if (inGame) PacketDistributor.sendToServer(new BeamPayload(i, down));
            }
        }
    }
}
