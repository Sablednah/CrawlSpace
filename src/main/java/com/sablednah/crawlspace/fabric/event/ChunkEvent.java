package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

public final class ChunkEvent {

    private ChunkEvent() {
    }

    public static final class Load extends Event {

        public static final Bus<Load> BUS = new Bus<>();
        private final Level level;
        private final LevelChunk chunk;
        private final boolean isNew;

        public Load(Level level, LevelChunk chunk, boolean isNew) {
            this.level = level;
            this.chunk = chunk;
            this.isNew = isNew;
        }

        public Level getLevel() {
            return level;
        }

        public LevelChunk getChunk() {
            return chunk;
        }

        /** Generated just now, rather than read from disk. */
        public boolean isNewChunk() {
            return isNew;
        }
    }
}
