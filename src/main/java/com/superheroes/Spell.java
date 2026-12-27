package com.superheroes;

public enum Spell {
    ERIF("Erif!", "Fuego"), LAEH("Laeh!", "Curación"), REIRRAB("Reirrab!", "Barrera"),
    TROPELET("Tropelet!", "Teletransporte"), TLOB("Tlob!", "Proyectil inverso"),
    NIAR("Niar!", "Lluvia arcana"), MOOB("Moob!", "Explosión mágica"),
    TIBBAR("Tibbar!", "Transmutación"), ETATIVEL("Etativel!", "Telequinesis");

    public final String word;
    public final String title;

    Spell(String word, String title) {
        this.word = word;
        this.title = title;
    }

    public static final int MAX_LEVEL = 4;
    private static final int[] XP = {0, 5, 15, 35, 70};
    private static final int[] KEYS = {8, 6, 4, 2, 0};

    public static int level(int xp) {
        int level = 0;
        while (level < MAX_LEVEL && xp >= XP[level + 1]) level++;
        return level;
    }

    public static int xpFor(int level) {
        return XP[level];
    }

    public static int keys(int level) {
        return KEYS[level];
    }
}
