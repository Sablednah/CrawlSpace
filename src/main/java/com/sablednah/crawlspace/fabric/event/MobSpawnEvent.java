package com.sablednah.crawlspace.fabric.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;

/** The two questions vanilla asks before a mob spawns. {@code DEFAULT} leaves vanilla's own answer. */
public final class MobSpawnEvent {

    private MobSpawnEvent() {
    }

    /** May this kind of mob spawn here (light, floor)? Asked before there is a mob. */
    public static final class SpawnPlacementCheck extends Event {

        public enum Result {
            SUCCEED, DEFAULT, FAIL
        }

        public static final Bus<SpawnPlacementCheck> BUS = new Bus<>();
        private final EntityType<?> type;
        private final ServerLevelAccessor level;
        private final EntitySpawnReason reason;
        private final BlockPos pos;
        private Result result = Result.DEFAULT;

        public SpawnPlacementCheck(EntityType<?> type, ServerLevelAccessor level, EntitySpawnReason reason, BlockPos pos) {
            this.type = type;
            this.level = level;
            this.reason = reason;
            this.pos = pos;
        }

        public EntityType<?> getEntityType() {
            return type;
        }

        public ServerLevelAccessor getLevel() {
            return level;
        }

        public EntitySpawnReason getSpawnType() {
            return reason;
        }

        public BlockPos getPos() {
            return pos;
        }

        public Result getResult() {
            return result;
        }

        public void setResult(Result result) {
            this.result = result;
        }
    }

    /** May this mob, made and placed by a spawner, stay where it is? */
    public static final class PositionCheck extends Event {

        public enum Result {
            SUCCEED, DEFAULT, FAIL
        }

        public static final Bus<PositionCheck> BUS = new Bus<>();
        private final Mob mob;
        private final ServerLevelAccessor level;
        private final EntitySpawnReason reason;
        private final SpawnerBlockEntity spawner;
        private Result result = Result.DEFAULT;

        public PositionCheck(Mob mob, ServerLevelAccessor level, EntitySpawnReason reason, SpawnerBlockEntity spawner) {
            this.mob = mob;
            this.level = level;
            this.reason = reason;
            this.spawner = spawner;
        }

        public Mob getEntity() {
            return mob;
        }

        public ServerLevelAccessor getLevel() {
            return level;
        }

        public EntitySpawnReason getSpawnType() {
            return reason;
        }

        /** Null for a spawner that is not a block (a minecart's). */
        public SpawnerBlockEntity getSpawner() {
            return spawner;
        }

        public Result getResult() {
            return result;
        }

        public void setResult(Result result) {
            this.result = result;
        }
    }
}
