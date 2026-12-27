package com.superheroes;

public enum Spell {
    ERIF("Erif!", "Fuego"),
    LAEH("Laeh!", "Curación"),
    REIRRAB("Reirrab!", "Barrera"),
    TROPELET("Tropelet!", "Teletransporte");

    public final String word;
    public final String title;

    Spell(String word, String title) {
        this.word = word;
        this.title = title;
    }

    public static final int MAX_LEVEL = 4;
    // Usos con efecto necesarios para cada nivel: cada vez cuesta mas
    private static final int[] XP = {0, 5, 15, 35, 70};
    // Letras del minijuego por nivel: 0 = automatico
    private static final int[] KEYS = {8, 6, 4, 2, 0};

    public static int level(int xp) {
        int level = 0;
        while (level < MAX_LEVEL && xp >= XP[level + 1]) level++;
        return level;
    }

    public static int keys(int level) {
        return KEYS[level];
    }
}
