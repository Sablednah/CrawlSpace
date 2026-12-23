package com.sablednah.crawlspace.fabric.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;

public final class PistonEvent {

    private PistonEvent() {
    }

    /** A piston is about to move. */
    public static final class Pre extends Event {

        public static final Bus<Pre> BUS = new Bus<>();
        private final Level level;
        private final BlockPos pos;
        private final Direction direction;
        private final boolean extending;

        public Pre(Level level, BlockPos pos, Direction direction, boolean extending) {
            this.level = level;
            this.pos = pos;
            this.direction = direction;
            this.extending = extending;
        }

        public Level getLevel() {
            return level;
        }

        /** The piston itself. */
        public BlockPos getPos() {
            return pos;
        }

        /** The way it faces, whether it pushes or pulls. */
        public Direction getDirection() {
            return direction;
        }

        /** What it would move, not worked out yet. */
        public PistonStructureResolver getStructureHelper() {
            return new PistonStructureResolver(level, pos, direction, extending);
        }
    }
}
