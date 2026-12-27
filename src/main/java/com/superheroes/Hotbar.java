package com.superheroes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Las cuatro teclas comunes a todas las clases: habilidad 1, 2, 3 y ulti. */
public final class Hotbar {
    // Recuerda que rayo se mantiene con cada tecla, para soltar el correcto
    private static final Map<UUID, Integer[]> HELD = new HashMap<>();

    /** La ulti de cada clase. Homo Magi no tiene: su tecla lanza el hechizo elegido. */
    public static Skill ulti(String hero) {
        return switch (hero) {
            case "project" -> Skill.ULTI;
            case "aetherium" -> Skill.DETENCION;
            case "chronoguard" -> Skill.REBOBINADO;
            case "geokinetic" -> Skill.TERREMOTO;
            case "technocrat" -> Skill.SOBRECARGA;
            case "siphon" -> Skill.ASIMILAR;
            default -> null;
        };
    }

    /** Habilidades activas desbloqueadas que se pueden poner en las teclas 1 a 3. */
    public static List<Skill> actives(String hero, java.util.function.Predicate<Skill> unlocked) {
        return java.util.Arrays.stream(Skill.values())
                .filter(s -> s.hero.equals(hero) && s.cost > 0 && s != ulti(hero) && unlocked.test(s))
                .toList();
    }

    private static Skill assigned(ServerPlayer player, int slot) {
        String hero = Zatanna.heroClass(player);
        Skill chosen = Skill.find(Zatanna.tag(player).getString("slot" + (slot + 1) + "_" + hero));
        if (chosen != null && Skills.has(player, chosen)) return chosen;
        List<Skill> list = actives(hero, s -> Skills.has(player, s));
        return slot < list.size() ? list.get(slot) : null;
    }

    public static void assign(ServerPlayer player, String data) {
        String[] p = data.split(":");
        if (p.length != 2) return;
        Skill skill = Skill.find(p[1]);
        if (skill == null || !Skills.has(player, skill) || !p[0].matches("[123]")) return;
        Zatanna.tag(player).putString("slot" + p[0] + "_" + skill.hero, skill.name());
        Extras.say(player, skill.title + " en la habilidad " + p[0]);
    }

    /** slot 0-2 = habilidades, 3 = ulti. */
    public static void onKey(Player sender, int slot, boolean down) {
        if (!(sender instanceof ServerPlayer player) || slot < 0 || slot > 3) return;
        Integer[] held = HELD.computeIfAbsent(player.getUUID(), k -> new Integer[4]);

        if (!down) {
            if (held[slot] != null) OpticBlast.onKey(player, held[slot], false);
            held[slot] = null;
            return;
        }
        String hero = Zatanna.heroClass(player);
        if (hero.isEmpty()) return;
        Skill skill = slot == 3 ? ulti(hero) : assigned(player, slot);

        if (hero.equals("magi")) {
            if (slot == 3) Zatanna.onAction(player, "cast", "");
            else if (skill != null) Zatanna.onAction(player, "cast_named", skill.name());
            return;
        }
        if (skill == null) {
            Extras.say(player, "No hay habilidad en esta tecla (Z para asignar)");
        } else if (hero.equals("project")) {
            int beam = switch (skill) {
                case OPTIC -> 0;
                case POTENTE -> 1;
                case AMPLIO -> 2;
                case ULTI -> 3;
                case PIERCE -> 4;
                default -> 5;
            };
            held[slot] = beam;
            OpticBlast.onKey(player, beam, true);
        } else {
            Powers.use(player, skill);
        }
    }
}
