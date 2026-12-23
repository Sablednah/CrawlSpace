package com.sablednah.crawlspace.fabric.event;


import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A spawner has made a mob and is about to put it in the world. Only spawners fire it here; Forge's is wider. */
public final class FinalizeSpawnEvent extends Event {

    /** The part of Forge's patched {@code BaseSpawner} that is used. */
    public record Spawner(BlockEntity getSpawnerBlockEntity) {
    }

    public static final Bus<FinalizeSpawnEvent> BUS = new Bus<>();
    private final Mob mob;
    private final Spawner spawner;

    public FinalizeSpawnEvent(Mob mob, Spawner spawner) {
        this.mob = mob;
        this.spawner = spawner;
    }

    public Mob getEntity() {
        return mob;
    }

    public Spawner getSpawner() {
        return spawner;
    }
}
