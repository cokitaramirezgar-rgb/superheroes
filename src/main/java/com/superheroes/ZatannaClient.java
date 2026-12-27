package com.superheroes;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Superheroes.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ZatannaClient {
    private static final KeyMapping MENU = new KeyMapping("key.superheroes.hechizos",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.superheroes");
    private static final KeyMapping CAST = new KeyMapping("key.superheroes.lanzar",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.superheroes");

    private static final KeyMapping MEDITATE = new KeyMapping("key.superheroes.meditar",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.superheroes");

    private static void onInput(MovementInputUpdateEvent event) {
        var player = event.getEntity();
        if (player.hasEffect(Extras.MEDITATING) || player.hasEffect(Extras.POSSESSED)) {
            var input = event.getInput();
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
            input.jumping = false;
            input.shiftKeyDown = false;
        }
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(MENU);
        event.register(CAST);
        event.register(MEDITATE);
        NeoForge.EVENT_BUS.addListener(ZatannaClient::onTick);
        NeoForge.EVENT_BUS.addListener(ZatannaClient::onInput);
    }

    private static void onTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().player == null) return;
        while (MENU.consumeClick()) send("menu", "");
        while (CAST.consumeClick()) send("cast", "");
        while (MEDITATE.consumeClick()) send("meditate", "");
    }

    private static void send(String action, String data) {
        PacketDistributor.sendToServer(new ActionPayload(action, data));
    }

    public static void receive(UiPayload payload) {
        String[] parts = payload.data().split(",");
        if (payload.action().equals("menu")) {
            Minecraft.getInstance().setScreen(new SpellMenu(parts));
        } else {
            Minecraft.getInstance().setScreen(new KeyGame(parts[0], parts[1]));
        }
    }

    /** Rueda de hechizos: se queda abierta hasta elegir o pulsar Esc. */
    private static final class SpellMenu extends Screen {
        private final String[] levels;

        SpellMenu(String[] levels) {
            super(Component.literal("Hechizos de Zatanna"));
            this.levels = levels;
        }

        @Override
        protected void init() {
            Spell[] spells = Spell.values();
            for (int i = 0; i < spells.length; i++) {
                Spell spell = spells[i];
                double angle = Math.PI * 2 * i / spells.length - Math.PI / 2;
                int x = width / 2 + (int) (Math.cos(angle) * 110) - 60;
                int y = height / 2 + (int) (Math.sin(angle) * 70) - 10;
                addRenderableWidget(Button.builder(
                        Component.literal(spell.word + " (" + levels[i] + "/" + Spell.MAX_LEVEL + ")"),
                        button -> {
                            send("select", spell.name());
                            onClose();
                        }).bounds(x, y, 120, 20).build());
            }
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.render(g, mouseX, mouseY, partial);
            g.drawCenteredString(font, title, width / 2, height / 2 - 4, 0xC080FF);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    /** El minijuego: escribir las letras en orden antes de que acabe el tiempo. */
    private static final class KeyGame extends Screen {
        private final String keys;
        private int typed;
        private int age;
        private boolean done;

        KeyGame(String word, String keys) {
            super(Component.literal(word));
            this.keys = keys;
        }

        @Override
        public void tick() {
            if (++age > 120) finish("");
        }

        @Override
        public boolean charTyped(char c, int modifiers) {
            // Pausa breve para que la tecla de lanzar no cuente como error
            if (age < 4 || done || !Character.isLetter(c)) return true;
            if (Character.toUpperCase(c) != keys.charAt(typed)) finish("");
            else if (++typed == keys.length()) finish(keys);
            return true;
        }

        private void finish(String result) {
            if (done) return;
            done = true;
            send("result", result);
            minecraft.setScreen(null);
        }

        @Override
        public void onClose() {
            finish("");
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.render(g, mouseX, mouseY, partial);
            int y = height / 2;
            g.drawCenteredString(font, title, width / 2, y - 40, 0xC080FF);
            for (int i = 0; i < keys.length(); i++) {
                int x = width / 2 - keys.length() * 10 + i * 20 + 10;
                int color = i < typed ? 0x55FF55 : i == typed ? 0xFFFF55 : 0xFFFFFF;
                g.drawCenteredString(font, String.valueOf(keys.charAt(i)), x, y - 4, color);
            }
            g.fill(width / 2 - 60, y + 20, width / 2 - 60 + Math.max(0, 120 - age), y + 24, 0xFFC080FF);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
