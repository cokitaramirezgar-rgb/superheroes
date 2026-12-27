package com.superheroes;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

/** El cuerpo que queda flotando mientras la mente esta fuera. */
public class MindBody extends PathfinderMob {
    public MindBody(EntityType<? extends MindBody> type, Level level) {
        super(type, level);
        setNoAi(true);
        setNoGravity(true);
        setInvulnerable(true);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
