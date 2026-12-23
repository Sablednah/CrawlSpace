package com.sablednah.crawlspace.fabric.event;

import com.mojang.datafixers.util.Either;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A spawner has made a mob and is about to put it in the world. Only spawners fire it here; NeoForge's is wider. */
public final class FinalizeSpawnEvent extends Event {

    public static final Bus<FinalizeSpawnEvent> BUS = new Bus<>();
    private final Mob mob;
    private final Either<BlockEntity, Entity> spawner;

    public FinalizeSpawnEvent(Mob mob, Either<BlockEntity, Entity> spawner) {
        this.mob = mob;
        this.spawner = spawner;
    }

    public Mob getEntity() {
        return mob;
    }

    public Either<BlockEntity, Entity> getSpawner() {
        return spawner;
    }
}
