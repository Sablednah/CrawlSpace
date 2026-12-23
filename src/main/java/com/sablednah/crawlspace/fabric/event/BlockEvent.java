package com.sablednah.crawlspace.fabric.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class BlockEvent {

    private BlockEvent() {
    }

    /** A player is about to break a block. */
    public static final class BreakEvent extends Event {

        public static final Bus<BreakEvent> BUS = new Bus<>();
        private final Level level;
        private final BlockPos pos;
        private final BlockState state;
        private final Player player;

        public BreakEvent(Level level, BlockPos pos, BlockState state, Player player) {
            this.level = level;
            this.pos = pos;
            this.state = state;
            this.player = player;
        }

        public Level getLevel() {
            return level;
        }

        public BlockPos getPos() {
            return pos;
        }

        public BlockState getState() {
            return state;
        }

        public Player getPlayer() {
            return player;
        }
    }

    /**
     * A player is about to place a block. Fired before the block is set, where NeoForge's fires after and puts it
     * back; and for block items only, not for every item that changes a block.
     */
    public static final class EntityPlaceEvent extends Event {

        public static final Bus<EntityPlaceEvent> BUS = new Bus<>();
        private final Level level;
        private final BlockPos pos;
        private final Entity entity;

        public EntityPlaceEvent(Level level, BlockPos pos, Entity entity) {
            this.level = level;
            this.pos = pos;
            this.entity = entity;
        }

        public Level getLevel() {
            return level;
        }

        public BlockPos getPos() {
            return pos;
        }

        public Entity getEntity() {
            return entity;
        }
    }
}
