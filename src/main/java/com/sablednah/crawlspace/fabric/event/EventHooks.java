package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;

/** Where NeoForge fires a spawn event for other mods to hear, Fabric has none, so this is vanilla's own call. */
public final class EventHooks {

    private EventHooks() {
    }

    public static SpawnGroupData finalizeMobSpawn(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
            EntitySpawnReason reason, SpawnGroupData data) {
        return mob.finalizeSpawn(level, difficulty, reason, data);
    }
}
