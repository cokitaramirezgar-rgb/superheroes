package com.superheroes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Menu de epocas y los tres minijuegos del ritual. */
public final class ContinuumClient {
    public static void receive(UiPayload payload) {
        var mc = Minecraft.getInstance();
        if (payload.action().equals("eras")) {
            mc.setScreen(new EraMenu(List.of(payload.data().split(","))));
        } else if (payload.action().equals("ritual")) {
            mc.setScreen(switch (payload.data()) {
                case "1" -> new Planes();
                case "2" -> new Timing();
                default -> new Words();
            });
        }
    }

    private static void send(String action, String data) {
        PacketDistributor.sendToServer(new ActionPayload(action, data));
    }

    private static final class EraMenu extends Screen {
        private final List<String> open;

        EraMenu(List<String> open) {
            super(Component.literal("SELECCIONAR DESTINO TEMPORAL"));
            this.open = open;
        }

        @Override
        protected void init() {
            int y = height / 2 - 60;
            for (Era era : Era.values()) {
                boolean available = open.contains(era.name());
                Button button = Button.builder(Component.literal(era.title + (available ? "" : " (bloqueada)")),
                        b -> {
                            send("travel", era.name());
                            onClose();
                        }).bounds(width / 2 - 80, y, 160, 20).build();
                button.active = available;
                addRenderableWidget(button);
                y += 24;
            }
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            super.render(g, mx, my, partial);
            g.drawCenteredString(font, title, width / 2, height / 2 - 78, 0x55FFFF);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    /** Base de las fases: tiempo limite, y cerrar cuenta como fallo. */
    private abstract static class Phase extends Screen {
        protected int age;
        private final int limit;
        private boolean done;

        Phase(String title, int seconds) {
            super(Component.literal(title));
            limit = seconds * 20;
        }

        protected void finish(boolean ok) {
            if (done) return;
            done = true;
            minecraft.setScreen(null);
            send("ritual", ok ? "ok" : "fail");
        }

        @Override
        public void tick() {
            if (++age > limit) finish(false);
        }

        @Override
        public void onClose() {
            finish(false);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            super.render(g, mx, my, partial);
            g.drawCenteredString(font, title, width / 2, height / 2 - 70, 0xC080FF);
            g.fill(width / 2 - 60, height / 2 + 60, width / 2 - 60 + 120 * Math.max(0, limit - age) / limit,
                    height / 2 + 64, 0xFFC080FF);
        }
    }

    private static final class Planes extends Phase {
        private static final String[] RUNES = {"I", "II", "III", "IV", "V"};
        private final List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3, 4));
        private int next;

        Planes() {
            super("Fase 1: alinea los planos (del I al V)", 8);
            Collections.shuffle(order);
        }

        @Override
        protected void init() {
            for (int slot = 0; slot < order.size(); slot++) {
                int rune = order.get(slot);
                addRenderableWidget(Button.builder(Component.literal(RUNES[rune]), button -> {
                    if (rune != next) finish(false);
                    else {
                        button.active = false;
                        if (++next == RUNES.length) finish(true);
                    }
                }).bounds(width / 2 - 98 + slot * 40, height / 2 - 10, 36, 20).build());
            }
        }
    }

    private static final class Timing extends Phase {
        private int hits;

        Timing() {
            super("Fase 2: pulsa ESPACIO en la zona verde (3 veces)", 15);
        }

        private int marker() {
            int t = (age * 6) % 400;
            return t < 200 ? t : 400 - t;
        }

        @Override
        public boolean keyPressed(int code, int scan, int modifiers) {
            if (code != GLFW.GLFW_KEY_SPACE) return super.keyPressed(code, scan, modifiers);
            int m = marker();
            if (m < 80 || m > 120) finish(false);
            else if (++hits == 3) finish(true);
            return true;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            super.render(g, mx, my, partial);
            int left = width / 2 - 100, y = height / 2;
            g.fill(left, y, left + 200, y + 12, 0xFF333333);
            g.fill(left + 80, y, left + 120, y + 12, 0xFF33AA33);
            g.fill(left + marker() - 2, y - 4, left + marker() + 2, y + 16, 0xFFFFFFFF);
            g.drawCenteredString(font, hits + " / 3", width / 2, y + 24, 0xFFFFFF);
        }
    }

    private static final class Words extends Phase {
        private static final String WORD = "ERBAAHCERB";
        private int typed;

        Words() {
            super("Fase 3: invoca la brecha", 10);
        }

        @Override
        public boolean charTyped(char c, int modifiers) {
            if (age < 4 || !Character.isLetter(c)) return true;
            if (Character.toUpperCase(c) != WORD.charAt(typed)) finish(false);
            else if (++typed == WORD.length()) finish(true);
            return true;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            super.render(g, mx, my, partial);
            g.drawCenteredString(font, "Erba Ahcerb!", width / 2, height / 2 - 20, 0xFFFFFF);
            g.drawCenteredString(font, WORD.substring(0, typed) + "_".repeat(WORD.length() - typed),
                    width / 2, height / 2, 0x55FF55);
        }
    }
}
