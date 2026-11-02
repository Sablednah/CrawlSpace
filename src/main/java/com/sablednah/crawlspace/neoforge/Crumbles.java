package com.sablednah.crawlspace.neoforge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Floors that crumble: stone brick, then cracked, then cobblestone, then gone.
 * Puzzle-room path blocks give way a moment after you step on them and re-form
 * a few seconds later, so a maze can never be left unsolvable. A pit trap's
 * tiles go faster, all nine together, and stay gone. Kept in memory: a
 * crumble cut short by a restart leaves whatever stage it had reached.
 */
public final class Crumbles {

    /** The stages a crumbling block passes through before it is gone. */
    private static final BlockState[] STAGES = {
            Blocks.STONE_BRICKS.defaultBlockState(),
            Blocks.CRACKED_STONE_BRICKS.defaultBlockState(),
            Blocks.COBBLESTONE.defaultBlockState()};

    /** A wooden bridge's stages: a plank, then half of one, then nothing. Crimson, which does not burn. */
    static final BlockState[] PLANKS = {
            Blocks.CRIMSON_PLANKS.defaultBlockState(),
            Blocks.CRIMSON_SLAB.defaultBlockState()};

    private static final class Crumble {
        BlockState[] stages = STAGES;
        final ServerLevel level;
        final List<BlockPos> blocks;
        final int interval;
        final int restoreAfter;
        final Runnable onCollapse;
        int stage;
        long next;
        long restoreAt = -1;

        Crumble(ServerLevel level, List<BlockPos> blocks, int interval, int restoreAfter, Runnable onCollapse) {
            this.level = level;
            this.blocks = blocks;
            this.interval = interval;
            this.restoreAfter = restoreAfter;
            this.onCollapse = onCollapse;
            this.next = level.getGameTime() + interval;
        }
    }

    private static final List<Crumble> ACTIVE = new ArrayList<>();
    private static final Set<BlockPos> BUSY = new HashSet<>();

    private Crumbles() {
    }

    /**
     * Starts the given blocks crumbling, unless any already is.
     *
     * @param interval     ticks per stage
     * @param restoreAfter ticks after collapse before the blocks re-form as stone brick, or -1 never
     * @param onCollapse   run as the last stage goes, or null
     */
    static void start(ServerLevel level, List<BlockPos> blocks, int interval, int restoreAfter, Runnable onCollapse) {
        start(level, blocks, interval, restoreAfter, onCollapse, STAGES);
    }

    /** As above, through the given stages: {@link #PLANKS} for a wooden bridge. */
    static void start(ServerLevel level, List<BlockPos> blocks, int interval, int restoreAfter, Runnable onCollapse, BlockState[] stages) {
        for (BlockPos p : blocks) {
            if (BUSY.contains(p)) {
                return;
            }
        }
        BUSY.addAll(blocks);
        Crumble c = new Crumble(level, List.copyOf(blocks), interval, restoreAfter, onCollapse);
        c.stages = stages;
        ACTIVE.add(c);
        level.playSound(null, blocks.get(0), stages == STAGES ? SoundEvents.STONE_HIT : SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 1f, 0.6f);
    }

    /** Whether a block is already crumbling (or waiting to come back). */
    static boolean busy(BlockPos p) {
        return BUSY.contains(p);
    }

    private record Later(ServerLevel level, long at, Runnable task) {
    }

    private static final List<Later> LATER = new ArrayList<>();

    /** Runs a task {@code ticks} from now: a pit's ladder, once whoever fell has landed. */
    static void later(ServerLevel level, int ticks, Runnable task) {
        LATER.add(new Later(level, level.getGameTime() + ticks, task));
    }

    public static void tick() {
        // Take what is due off the list before running any of it: a task may schedule another (a portcullis
        // that drops and is due to rise; a spawner burning out), and adding to the list mid-loop threw a
        // ConcurrentModificationException that took Sable's whole server down (2026-10-11).
        List<Later> due = new ArrayList<>();
        for (Iterator<Later> l = LATER.iterator(); l.hasNext();) {
            Later t = l.next();
            if (t.level().getGameTime() >= t.at()) {
                l.remove();
                due.add(t);
            }
        }
        for (Later t : due) {
            t.task().run();
        }
        // A copy for the same reason: a collapse runs its own code, which may start another crumble.
        for (Crumble c : new ArrayList<>(ACTIVE)) {
            long now = c.level.getGameTime();
            if (c.restoreAt >= 0) {
                if (now >= c.restoreAt) {
                    // Not into a chunk nobody is in: reading it would load it from disk. It waits until it is back.
                    boolean loaded = true;
                    for (BlockPos p : c.blocks) {
                        loaded &= c.level.isLoaded(p);
                    }
                    if (!loaded) {
                        continue;
                    }
                    for (BlockPos p : c.blocks) {
                        if (c.level.getBlockState(p).isAir()) {
                            c.level.setBlock(p, c.stages[0], 3);
                        }
                    }
                    BUSY.removeAll(c.blocks);
                    ACTIVE.remove(c);
                }
                continue;
            }
            if (now < c.next) {
                continue;
            }
            c.stage++;
            c.next = now + c.interval;
            boolean gone = c.stage >= c.stages.length;
            for (BlockPos p : c.blocks) {
                BlockState was = c.level.getBlockState(p);
                c.level.setBlock(p, gone ? Blocks.AIR.defaultBlockState() : c.stages[c.stage], 3);
                c.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, was), p.getX() + 0.5, p.getY() + 0.9,
                        p.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0.05);
            }
            boolean wood = c.stages != STAGES;
            c.level.playSound(null, c.blocks.get(0), wood ? (gone ? SoundEvents.WOOD_BREAK : SoundEvents.WOOD_HIT)
                    : gone ? SoundEvents.GRAVEL_BREAK : SoundEvents.STONE_BREAK,
                    SoundSource.BLOCKS, 1f, gone ? 0.7f : 1.1f);
            if (gone) {
                if (c.onCollapse != null) {
                    c.onCollapse.run();
                }
                if (c.restoreAfter >= 0) {
                    c.restoreAt = now + c.restoreAfter;
                } else {
                    BUSY.removeAll(c.blocks);
                    ACTIVE.remove(c);
                }
            }
        }
    }

    public static void clear() {
        LATER.clear();
        ACTIVE.clear();
        BUSY.clear();
    }
}
