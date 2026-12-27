package com.superheroes;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Superheroes.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ZatannaClient {
    private static final KeyMapping MENU = key("menu", GLFW.GLFW_KEY_Z);
    private static final KeyMapping MEDITATE = key("meditar", GLFW.GLFW_KEY_B);
    private static final KeyMapping TREE = key("arbol", GLFW.GLFW_KEY_K);
    private static int energy, maxEnergy, points, hudTime = -1000;

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.superheroes." + name, InputConstants.Type.KEYSYM, code,
                "key.categories.superheroes");
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        for (KeyMapping k : new KeyMapping[] {MENU, MEDITATE, TREE}) event.register(k);
        NeoForge.EVENT_BUS.addListener(ZatannaClient::onTick);
        NeoForge.EVENT_BUS.addListener(ZatannaClient::onInput);
    }

    @SubscribeEvent
    public static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Superheroes.MODID, "energia"), (g, delta) -> {
            var mc = Minecraft.getInstance();
            // Si el servidor deja de informar (sin clase), la barra se oculta
            if (mc.player == null || mc.options.hideGui || Math.abs(mc.player.tickCount - hudTime) > 40) return;
            int y = g.guiHeight() - 20;
            g.fill(8, y, 110, y + 8, 0xAA000000);
            g.fill(9, y + 1, 9 + 100 * energy / Math.max(1, maxEnergy), y + 7, 0xFFC080FF);
            g.drawString(mc.font, "Energía " + energy + "/" + maxEnergy + "  Puntos " + points, 8, y - 11, 0xFFFFFF);
        });
    }

    private static void onTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().player == null) return;
        while (MENU.consumeClick()) send("menu", "");
        while (MEDITATE.consumeClick()) send("meditate", "");
        while (TREE.consumeClick()) send("tree", "");
    }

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

    private static void send(String action, String data) {
        PacketDistributor.sendToServer(new ActionPayload(action, data));
    }

    public static void receive(UiPayload payload) {
        var mc = Minecraft.getInstance();
        String[] p = payload.data().split("\\|", -1);
        switch (payload.action()) {
            case "hud" -> {
                energy = Integer.parseInt(p[0]);
                maxEnergy = Integer.parseInt(p[1]);
                points = Integer.parseInt(p[2]);
                if (mc.player != null) hudTime = mc.player.tickCount;
            }
            case "game" -> mc.setScreen(new KeyGame(p[0], p[1]));
            case "menu" -> mc.setScreen(new SkillMenu(p[0], List.of(p[2].split(",")), p[3].split(",")));
            case "tree" -> mc.setScreen(new TreeScreen(p[0], p[1], List.of(p[2].split(","))));
            case "arts" -> mc.setScreen(new ArtMenu(Integer.parseInt(p[0])));
            default -> ContinuumClient.receive(payload);
        }
    }

    /** Rueda de habilidades activas. 1, 2 o 3 sobre una la pone en esa tecla. */
    private static final class SkillMenu extends Screen {
        private final String hero;
        private final List<String> unlocked;
        private final String[] levels;
        private final List<Button> buttons = new ArrayList<>();
        private List<Skill> skills = List.of();

        SkillMenu(String hero, List<String> unlocked, String[] levels) {
            super(Component.literal("Habilidades"));
            this.hero = hero;
            this.unlocked = unlocked;
            this.levels = levels;
        }

        @Override
        protected void init() {
            buttons.clear();
            skills = Hotbar.actives(hero, s -> unlocked.contains(s.name()));
            boolean magi = hero.equals("magi");
            for (int i = 0; i < skills.size(); i++) {
                Skill skill = skills.get(i);
                double angle = Math.PI * 2 * i / skills.size() - Math.PI / 2;
                int x = width / 2 + (int) (Math.cos(angle) * 140) - 60;
                int y = height / 2 + (int) (Math.sin(angle) * 90) - 10;
                String label = magi ? skill.title + " (" + levels[Spell.valueOf(skill.name()).ordinal()] + "/4)"
                        : skill.title;
                buttons.add(addRenderableWidget(Button.builder(Component.literal(label), button -> {
                    if (magi) {
                        send("select", skill.name());
                        onClose();
                    }
                }).bounds(x, y, 120, 20).build()));
            }
        }

        @Override
        public boolean keyPressed(int code, int scan, int modifiers) {
            if (code >= GLFW.GLFW_KEY_1 && code <= GLFW.GLFW_KEY_3) {
                for (int i = 0; i < buttons.size(); i++) {
                    if (buttons.get(i).isHovered()) {
                        send("bind", (code - GLFW.GLFW_KEY_1 + 1) + ":" + skills.get(i).name());
                    }
                }
                return true;
            }
            return super.keyPressed(code, scan, modifiers);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.render(g, mouseX, mouseY, partial);
            g.drawCenteredString(font, "1 2 3: asignar a una tecla", width / 2, height / 2 - 10, 0xC080FF);
            if (hero.equals("magi")) {
                g.drawCenteredString(font, "Clic: elegir para la tecla de ulti", width / 2, height / 2 + 4, 0xC080FF);
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    /** Rueda de Artes Prohibidas aprendidas. */
    private static final class ArtMenu extends Screen {
        private final int known;

        ArtMenu(int known) {
            super(Component.literal("Artes Prohibidas"));
            this.known = known;
        }

        @Override
        protected void init() {
            for (int i = 0; i < known; i++) {
                int index = i;
                double angle = Math.PI * 2 * i / known - Math.PI / 2;
                int x = width / 2 + (int) (Math.cos(angle) * 130) - 70;
                int y = height / 2 + (int) (Math.sin(angle) * 80) - 10;
                addRenderableWidget(Button.builder(Component.literal(Special.Art.values()[i].title), button -> {
                    send("art_pick", String.valueOf(index));
                    onClose();
                }).bounds(x, y, 140, 20).build());
            }
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.render(g, mouseX, mouseY, partial);
            g.drawCenteredString(font, title, width / 2, height / 2 - 5, 0x9060C0);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    /** Arbol de habilidades: clic en un nodo conectado para comprarlo. */
    private static final class TreeScreen extends Screen {
        private final String hero, available;
        private final List<String> unlocked;

        TreeScreen(String hero, String available, List<String> unlocked) {
            super(Component.literal(hero.equals("magi") ? "Homo Magi"
                    : Character.toUpperCase(hero.charAt(0)) + hero.substring(1)));
            this.hero = hero;
            this.available = available;
            this.unlocked = unlocked;
        }

        private int x(Skill s) {
            return width / 2 + s.col * 45 - 12;
        }

        private int y(Skill s) {
            return height / 2 - 75 + s.row * 45;
        }

        private boolean over(Skill s, double mx, double my) {
            return s.hero.equals(hero) && mx >= x(s) && mx < x(s) + 24 && my >= y(s) && my < y(s) + 24;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.render(g, mouseX, mouseY, partial);
            g.drawCenteredString(font, title, width / 2, height / 2 - 105, 0xFFFFFF);
            g.drawCenteredString(font, "Puntos de habilidad: " + available, width / 2, height / 2 - 92, 0x80FF40);

            for (Skill s : Skill.values()) {
                if (!s.hero.equals(hero) || s.parent == null) continue;
                int color = unlocked.contains(s.name()) ? 0xFFD07030 : 0xFF555555;
                int px = x(s.parent) + 12, py = y(s.parent) + 24;
                int cx = x(s) + 12, cy = y(s);
                int mid = cy - 8;
                g.fill(px - 1, py, px + 1, mid + 1, color);
                g.fill(Math.min(px, cx) - 1, mid - 1, Math.max(px, cx) + 1, mid + 1, color);
                g.fill(cx - 1, mid, cx + 1, cy, color);
            }
            Skill hovered = null;
            for (Skill s : Skill.values()) {
                if (!s.hero.equals(hero)) continue;
                boolean open = unlocked.contains(s.name());
                g.fill(x(s), y(s), x(s) + 24, y(s) + 24, open ? 0xFFB08818 : 0xFF777777);
                g.renderItem(new ItemStack(s.icon), x(s) + 4, y(s) + 4);
                if (over(s, mouseX, mouseY)) hovered = s;
            }
            if (hovered != null) {
                List<Component> tip = new ArrayList<>();
                tip.add(Component.literal(hovered.title));
                tip.add(Component.literal(hovered.description));
                if (hovered.cost > 0) {
                    tip.add(Component.literal("Energía: " + hovered.cost
                            + "  Enfriamiento: " + hovered.cooldown / 20.0 + " s"));
                }
                tip.add(Component.literal(unlocked.contains(hovered.name()) ? "Desbloqueada" : "Clic: 1 punto"));
                g.renderComponentTooltip(font, tip, mouseX, mouseY);
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            for (Skill s : Skill.values()) {
                if (over(s, mouseX, mouseY) && !unlocked.contains(s.name())) {
                    send("buy", s.name());
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    /** El minijuego: escribir las letras en orden antes de que acabe el tiempo. */
    private static final class KeyGame extends Screen {
        private final String keys;
        private int typed, age;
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
