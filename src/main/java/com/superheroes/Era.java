package com.superheroes;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public enum Era {
    PREHISTORIA("Prehistoria"), ANTIGUEDAD("Antigüedad"), MEDIEVAL("Edad Media"),
    ACTUALIDAD("Actualidad"), FUTURO("Futuro");

    public final String title;

    Era(String title) {
        this.title = title;
    }

    public ResourceKey<Level> key() {
        if (this == ACTUALIDAD) return Level.OVERWORLD;
        return ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.fromNamespaceAndPath(Superheroes.MODID, name().toLowerCase(java.util.Locale.ROOT)));
    }

    /** La epoca de una dimension, o null si no pertenece al Continuum. */
    public static Era of(Level level) {
        for (Era e : values()) if (level.dimension() == e.key()) return e;
        return null;
    }

    public static Era find(String name) {
        for (Era e : values()) if (e.name().equalsIgnoreCase(name)) return e;
        return null;
    }
}
