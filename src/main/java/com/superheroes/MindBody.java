package com.superheroes;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

/** El cuerpo que queda flotando mientras la mente esta fuera. */
public class MindBody extends PathfinderMob implements Owned {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(MindBody.class, EntityDataSerializers.OPTIONAL_UUID);

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
    }

    @Override
    public UUID owner() {
        return entityData.get(OWNER).orElse(getUUID());
    }

    public void setOwner(UUID id) {
        entityData.set(OWNER, Optional.of(id));
    }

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
