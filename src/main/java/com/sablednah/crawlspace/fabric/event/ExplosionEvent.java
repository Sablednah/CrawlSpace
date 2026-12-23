package com.sablednah.crawlspace.fabric.event;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public final class ExplosionEvent {

    private ExplosionEvent() {
    }

    /** The blocks an explosion is about to break. Take some out of the list to spare them. */
    public static final class Detonate extends Event {

        public static final Bus<Detonate> BUS = new Bus<>();
        private final Level level;
        private final List<BlockPos> blocks;

        public Detonate(Level level, List<BlockPos> blocks) {
            this.level = level;
            this.blocks = blocks;
        }

        public Level getLevel() {
            return level;
        }

        public List<BlockPos> getAffectedBlocks() {
            return blocks;
        }
    }
}
