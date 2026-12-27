package com.superheroes;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Los dos arboles. Columnas: nombre, descripcion, energia, enfriamiento (s),
 * nodo padre (null = inicial), columna, fila, icono.
 * En los rayos sostenidos la energia es por segundo.
 */
public enum Skill {
    OPTIC("project", "Optic Blast (X)", "Rayo que destruye bloques", 20, 0.5, null, 0, 0, Items.REDSTONE),
    PIERCE("project", "Rayo perforante (B)", "Atraviesa enemigos alineados", 25, 6, null, -2, 0, Items.ARROW),
    PULSE("project", "Pulso óptico (Z)", "Explosión a tu alrededor", 30, 8, null, 2, 0, Items.FIRE_CHARGE),
    POTENTE("project", "Ráfaga potente (G)", "Rayo grueso con más daño", 60, 3, OPTIC, 0, 1, Items.BLAZE_POWDER),
    LENTE("project", "Lente perforante", "Pasiva: perforar no pierde daño", 0, 0, PIERCE, -2, 1, Items.SPYGLASS),
    EXPANSIVO("project", "Pulso expansivo", "Pasiva: pulso de mayor radio", 0, 0, PULSE, 2, 1, Items.ENDER_EYE),
    AMPLIO("project", "Ráfaga amplia (V)", "Golpea a varios a la vez", 40, 3, POTENTE, 0, 2, Items.GLOWSTONE_DUST),
    ENFOQUE("project", "Enfoque rubí", "Pasiva: +25% de daño", 0, 0, POTENTE, -1, 2, Items.DIAMOND_SWORD),
    BATERIA("project", "Batería óptica", "Pasiva: +50 de energía máxima", 0, 0, LENTE, -2, 2, Items.REDSTONE_BLOCK),
    SOLAR("project", "Absorción solar", "Pasiva: recargas el doble bajo el sol", 0, 0, EXPANSIVO, 2, 2, Items.SUNFLOWER),
    ULTI("project", "Descarga total (R)", "Ulti que destruye terreno", 100, 60, AMPLIO, 0, 3, Items.NETHER_STAR),

    ERIF("magi", "Erif!", "Fuego: quema o enciende hornos", 15, 3, null, -3, 0, Items.FIRE_CHARGE),
    LAEH("magi", "Laeh!", "Curación", 20, 4, null, -1, 0, Items.GLISTERING_MELON_SLICE),
    REIRRAB("magi", "Reirrab!", "Barrera", 40, 30, null, 1, 0, Items.SHIELD),
    TROPELET("magi", "Tropelet!", "Teletransporte", 20, 3, null, 3, 0, Items.ENDER_PEARL),
    TLOB("magi", "Tlob!", "Proyectil mágico directo", 15, 2, ERIF, -3, 1, Items.AMETHYST_SHARD),
    ATNAC("magi", "Conjuración inversa", "Pasiva: a veces recuperas energía", 0, 0, LAEH, -1, 1, Items.ENCHANTED_BOOK),
    RESIST("magi", "Resistencia mística", "Pasiva: -50% de daño mágico", 0, 0, REIRRAB, 1, 1, Items.TOTEM_OF_UNDYING),
    ETATIVEL("magi", "Etativel!", "Lanza al enemigo por los aires", 20, 4, TROPELET, 3, 1, Items.FEATHER),
    NIAR("magi", "Niar!", "Lluvia de proyectiles", 30, 8, TLOB, -3, 2, Items.END_CRYSTAL),
    MOOB("magi", "Moob!", "Explosión que daña y empuja", 40, 12, TLOB, -1, 2, Items.TNT),
    TIBBAR("magi", "Tibbar!", "Transforma al enemigo en una maceta", 35, 15, ETATIVEL, 3, 2, Items.FLOWER_POT),
    LATIGO("aetherium", "Látigo místico (X)", "Atrae y daña al objetivo", 15, 3, null, -2, 0, Items.BLAZE_ROD),
    PORTAL("aetherium", "Portal (B)", "Une tu posición con el punto que miras", 40, 15, null, 0, 0, Items.ENDER_EYE),
    ESCUDO("aetherium", "Escudo místico (Z)", "Resistencia y absorción", 30, 15, null, 2, 0, Items.SHIELD),
    ROCA("geokinetic", "Proyectil de roca (X)", "Daña y empuja", 15, 2, null, -2, 0, Items.COBBLESTONE),
    MURO("geokinetic", "Muro de piedra (B)", "Muro temporal de defensa", 30, 10, null, 0, 0, Items.STONE_BRICKS),
    SISMO("geokinetic", "Onda sísmica (Z)", "Lanza por los aires a quien esté cerca", 40, 12, null, 2, 0, Items.IRON_PICKAXE),
    DESCARGA("chronoguard", "Descarga futurista (X)", "Disparo de energía", 15, 2, null, -2, 0, Items.GOLD_INGOT),
    CAMPO("chronoguard", "Campo protector (B)", "Gran resistencia temporal", 35, 18, null, 0, 0, Items.DIAMOND_CHESTPLATE),
    ESTASIS("chronoguard", "Estasis temporal (Z)", "Casi detiene a los enemigos cercanos", 50, 25, null, 2, 0, Items.CLOCK),
    DARDO("technocrat", "Dardo aturdidor (X)", "Daña y ralentiza", 12, 2, null, -2, 0, Items.ARROW),
    GRANADA("technocrat", "Granada (B)", "Explota sin romper bloques", 30, 8, null, 0, 0, Items.TNT),
    GANCHO("technocrat", "Gancho (Z)", "Te impulsa hacia donde miras", 20, 4, null, 2, 0, Items.TRIPWIRE_HOOK),
    DRENAR("siphon", "Drenar vida (X)", "Daña de cerca y te cura", 20, 4, null, -2, 0, Items.REDSTONE),
    ROBAR("siphon", "Robar fuerza (B)", "Te apropias de la fuerza del objetivo", 35, 25, null, 0, 0, Items.IRON_SWORD),
    MIMETISMO("siphon", "Mimetismo (Z)", "Copia rasgos y efectos del objetivo", 40, 30, null, 2, 0, Items.SPIDER_EYE);

    public final String hero, title, description;
    public final int cost, cooldown, col, row;
    public final Skill parent;
    public final Item icon;

    Skill(String hero, String title, String description, int cost, double seconds,
          Skill parent, int col, int row, Item icon) {
        this.hero = hero;
        this.title = title;
        this.description = description;
        this.cost = cost;
        this.cooldown = (int) (seconds * 20);
        this.parent = parent;
        this.col = col;
        this.row = row;
        this.icon = icon;
    }

    public static Skill find(String name) {
        for (Skill s : values()) if (s.name().equalsIgnoreCase(name)) return s;
        return null;
    }
}
