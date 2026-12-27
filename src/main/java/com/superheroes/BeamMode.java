package com.superheroes;

/** Los cuatro ataques. Cambia estos numeros para balancear. */
public enum BeamMode {
    //        radio  dano  empuje  energia por tick
    NORMAL   (0.10F,  6F,  1.0,    1),
    POTENTE  (0.30F, 14F,  2.0,    3),
    AMPLIO   (1.50F,  5F,  0.8,    2),
    ULTI     (3.00F, 20F,  2.5,    0),
    PERFORANTE(0.07F, 14F, 0.5,    0);

    public final float radius;
    public final float damage;
    public final double knockback;
    public final int cost;

    BeamMode(float radius, float damage, double knockback, int cost) {
        this.radius = radius;
        this.damage = damage;
        this.knockback = knockback;
        this.cost = cost;
    }

    public static BeamMode byId(int id) {
        return values()[Math.floorMod(id, values().length)];
    }
}
