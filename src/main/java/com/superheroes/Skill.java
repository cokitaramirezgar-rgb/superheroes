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
    MIMETISMO("siphon", "Mimetismo (Z)", "Copia rasgos y efectos del objetivo", 40, 30, null, 2, 0, Items.SPIDER_EYE),
    BRECHA("aetherium", "Brecha corta (G)", "Visitas el pasado 60 s y regresas", 60, 120, LATIGO, -2, 1, Items.ENDER_PEARL),
    BUCLE("aetherium", "Bucle temporal (V)", "El objetivo vuelve al mismo sitio 5 s", 30, 12, BRECHA, -2, 2, Items.COMPASS),
    DETENCION("aetherium", "Detención total (R)", "Congela a todos los mobs cercanos", 100, 60, BUCLE, -2, 3, Items.NETHER_STAR),
    MAESTRIA_GEMA("aetherium", "Guardián de la gema", "Pasiva: la Gema recarga en la mitad", 0, 0, PORTAL, 0, 1, Items.EMERALD),
    RESERVA("aetherium", "Reserva arcana", "Pasiva: +50 de energía", 0, 0, MAESTRIA_GEMA, 0, 2, Items.AMETHYST_BLOCK),
    PREMONICION("aetherium", "Premonición", "Pasiva: 15% de esquivar el daño", 0, 0, RESERVA, 0, 3, Items.SPYGLASS),
    FLUJO("aetherium", "Flujo místico", "Pasiva: recargas el doble", 0, 0, ESCUDO, 2, 1, Items.GLOWSTONE_DUST),
    LEVITACION("aetherium", "Levitación", "Pasiva: caes despacio", 0, 0, FLUJO, 2, 2, Items.FEATHER),
    SALTO("chronoguard", "Salto temporal (G)", "Avanzas 10 bloques al instante", 20, 5, DESCARGA, -2, 1, Items.ENDER_PEARL),
    ACELERON("chronoguard", "Acelerón (V)", "Velocidad y prisa durante 10 s", 35, 25, SALTO, -2, 2, Items.SUGAR),
    REBOBINADO("chronoguard", "Rebobinado (R)", "Vuelves a como estabas hace 5 s", 80, 60, ACELERON, -2, 3, Items.CLOCK),
    BATERIA_T("chronoguard", "Célula del futuro", "Pasiva: +50 de energía", 0, 0, CAMPO, 0, 1, Items.REDSTONE_BLOCK),
    VIAJERO("chronoguard", "Viajero experto", "Pasiva: todas las épocas y menos espera", 0, 0, BATERIA_T, 0, 2, Items.RECOVERY_COMPASS),
    SAQUEO("chronoguard", "Cazador de reliquias", "Pasiva: más recursos de cada época", 0, 0, VIAJERO, 0, 3, Items.BRUSH),
    RECARGA("chronoguard", "Recarga cuántica", "Pasiva: recargas el doble", 0, 0, ESTASIS, 2, 1, Items.GLOWSTONE_DUST),
    ESCUDO_AUTO("chronoguard", "Escudo automático", "Pasiva: te protege con poca vida", 0, 0, RECARGA, 2, 2, Items.SHIELD),
    CORAZA("geokinetic", "Coraza pétrea (G)", "Armadura de piedra temporal", 30, 20, ROCA, -2, 1, Items.COBBLED_DEEPSLATE),
    AGARRE("geokinetic", "Agarre de tierra (V)", "Atrapa los pies de los enemigos", 35, 15, CORAZA, -2, 2, Items.HANGING_ROOTS),
    TERREMOTO("geokinetic", "Terremoto (R)", "Sacude una gran área", 100, 60, AGARRE, -2, 3, Items.NETHERITE_PICKAXE),
    SENTIDO("geokinetic", "Sentido mineral", "Agachado: localiza el mineral cercano", 0, 0, MURO, 0, 1, Items.DIAMOND_ORE),
    DOMINIO("geokinetic", "Dominio de la tierra", "+25% de daño sobre terreno natural", 0, 0, SENTIDO, 0, 2, Items.GRASS_BLOCK),
    PIEL("geokinetic", "Piel de granito", "-20% de daño sobre terreno natural", 0, 0, DOMINIO, 0, 3, Items.GRANITE),
    VETA("geokinetic", "Veta profunda", "+50 de energía", 0, 0, SISMO, 2, 1, Items.EMERALD_BLOCK),
    CANTERO("geokinetic", "Manos de cantero", "Picas más rápido", 0, 0, VETA, 2, 2, Items.GOLDEN_PICKAXE),
    PROPULSOR("technocrat", "Propulsor (G)", "Impulso hacia donde miras", 20, 5, DARDO, -2, 1, Items.FIREWORK_ROCKET),
    TORRETA("technocrat", "Torreta (V)", "Dispara sola durante 20 s", 40, 30, PROPULSOR, -2, 2, Items.DISPENSER),
    SOBRECARGA("technocrat", "Sobrecarga (R)", "Despliega tres torretas y te acelera", 100, 90, TORRETA, -2, 3, Items.BEACON),
    MODULAR("technocrat", "Arsenal modular", "Las torretas duran el doble", 0, 0, GRANADA, 0, 1, Items.CRAFTING_TABLE),
    NANOBOTS("technocrat", "Nanobots", "Reparan tu armadura poco a poco", 0, 0, MODULAR, 0, 2, Items.IRON_NUGGET),
    PILA("technocrat", "Pila de reserva", "+50 de energía", 0, 0, NANOBOTS, 0, 3, Items.COPPER_BLOCK),
    DINAMO("technocrat", "Dinamo", "Recargas el doble", 0, 0, GANCHO, 2, 1, Items.LIGHTNING_ROD),
    AMORTIGUADOR("technocrat", "Amortiguadores", "Sin daño por caída", 0, 0, DINAMO, 2, 2, Items.IRON_BOOTS),
    ESTALLIDO("siphon", "Estallido (G)", "Libera la carga almacenada", 15, 8, DRENAR, -2, 1, Items.FIRE_CHARGE),
    REPARTIR("siphon", "Vida compartida (V)", "Drena y cura a los jugadores cercanos", 35, 20, ESTALLIDO, -2, 2, Items.GOLDEN_APPLE),
    ASIMILAR("siphon", "Asimilación (R)", "Activa los rasgos de tu registro", 80, 90, REPARTIR, -2, 3, Items.DRAGON_BREATH),
    KINETICA("siphon", "Absorción cinética", "El daño recibido se vuelve carga", 0, 0, ROBAR, 0, 1, Items.SHIELD),
    REGISTRO("siphon", "Registro", "Drenar guarda el rasgo de la criatura", 0, 0, KINETICA, 0, 2, Items.WRITABLE_BOOK),
    HAMBRE("siphon", "Hambre evolutiva", "+50 de energía", 0, 0, REGISTRO, 0, 3, Items.ROTTEN_FLESH),
    TOQUE("siphon", "Toque sifón", "Tus golpes te curan", 0, 0, MIMETISMO, 2, 1, Items.WITHER_ROSE),
    METABOLISMO("siphon", "Metabolismo", "Recargas el doble", 0, 0, TOQUE, 2, 2, Items.COOKED_BEEF);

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
