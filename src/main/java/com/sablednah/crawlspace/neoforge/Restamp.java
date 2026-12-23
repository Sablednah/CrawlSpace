package com.sablednah.crawlspace.neoforge;

import java.util.ArrayDeque;
import java.util.Deque;

import com.sablednah.crawlspace.CrawlSpace;
import com.sablednah.crawlspace.build.Blueprint;
import com.sablednah.crawlspace.neoforge.worldgen.DungeonPiece;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import com.sablednah.crawlspace.fabric.event.ChunkEvent;

/**
 * Ours is the cutter, never the cut (Sable). The dungeon places in the last
 * worldgen step, after mineshafts, ores and springs, so within its own chunk
 * nothing comes after it. But a chunk decorated later spills its features a
 * few blocks into its neighbours, and those can land in a dungeon already
 * built: tuff, gravel, clay, moss, granite, water, the odd ore. Measured with
 * {@code /crawlspace breaches} on three fresh dungeons on the rig: 0.3 to 1% of
 * the shell, every one a gap protection could not hold.
 *
 * <p>A chunk is only loaded as a full chunk once every neighbour has finished
 * its features, so nothing can spill into it after that. Each new chunk inside
 * a dungeon is therefore put right once, the tick after it loads (the event may
 * not touch the level itself): every block the blueprint sets that is not the
 * block it should be is set again.</p>
 */
public final class Restamp {

    private static final ResourceKey<Structure> DUNGEON = ResourceKey.create(Registries.STRUCTURE,
            Identifier.fromNamespaceAndPath(CrawlSpace.MODID, "dungeon"));

    /** @param tries how many ticks it has waited for its dungeon's plan */
    private record Pending(ResourceKey<Level> dimension, ChunkPos chunk, int tries) {
    }

    private static final Deque<Pending> QUEUE = new ArrayDeque<>();
    /**
     * Server time spent putting chunks right per tick. Each chunk is a few
     * tens of thousands of block reads; a count of chunks (it was four) cost
     * whatever four happened to cost, and on a busy server that was too much.
     * At least one chunk always goes, so the queue cannot stall.
     */
    private static final long BUDGET_NANOS = 3_000_000L;
    /** Ticks a chunk waits for its dungeon to be planned before it is given up on (about a minute). */
    private static final int MAX_TRIES = 1200;

    private Restamp() {
    }

    public static void onLoad(ChunkEvent.Load e) {
        if (e.isNewChunk() && e.getLevel() instanceof ServerLevel level) {
            synchronized (QUEUE) {
                QUEUE.add(new Pending(level.dimension(), e.getChunk().getPos(), 0));
            }
        }
    }

    public static void tick(net.minecraft.server.MinecraftServer server) {
        long until = System.nanoTime() + BUDGET_NANOS;
        java.util.List<Pending> later = null;
        int size;
        synchronized (QUEUE) {
            size = QUEUE.size();
        }
        // Each entry is looked at no more than once a tick, so a chunk put back to wait is not polled again at once.
        for (int n = 0; n < size && (n == 0 || System.nanoTime() < until); n++) {
            Pending p;
            synchronized (QUEUE) {
                p = QUEUE.poll();
            }
            if (p == null) {
                break;
            }
            ServerLevel level = server.getLevel(p.dimension());
            if (level != null && level.hasChunk(p.chunk().x(), p.chunk().z()) && !stamp(level, p.chunk()) && p.tries() < MAX_TRIES) {
                if (later == null) {
                    later = new java.util.ArrayList<>();
                }
                later.add(new Pending(p.dimension(), p.chunk(), p.tries() + 1));
            }
        }
        if (later != null) {
            synchronized (QUEUE) {
                QUEUE.addAll(later);
            }
        }
    }

    public static void clear() {
        synchronized (QUEUE) {
            QUEUE.clear();
        }
    }

    /** Puts a chunk right; false if a dungeon in it has no plan built yet, so the chunk should wait. */
    private static boolean stamp(ServerLevel level, ChunkPos chunk) {
        Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(DUNGEON);
        if (structure == null) {
            return true;
        }
        for (StructureStart start : level.structureManager().startsForStructure(chunk.x(), chunk.z(), s -> s == structure)) {
            for (StructurePiece piece : start.getPieces()) {
                if (piece instanceof DungeonPiece d && d.site().planner() == Site.PLANNER_VERSION) {
                    // Never planned on the server thread: a dungeon not in memory is planned elsewhere, and waited for.
                    Site.Built built = d.site().ready();
                    if (built == null) {
                        return d.site().failed(); // a plan that failed is done with, not waited for
                    }
                    stamp(level, chunk, d, built);
                }
            }
        }
        return true;
    }

    private static void stamp(ServerLevel level, ChunkPos chunk, DungeonPiece piece, Site.Built built) {
        Site site = piece.site();
        Blueprint bp = built.blueprint();
        BlockPos o = site.origin();
        var box = piece.getBoundingBox();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int fixed = 0;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                if (!piece.owns(x - o.getX(), z - o.getZ())) {
                    continue;
                }
                Blueprint.Column col = bp.column(x - o.getX(), z - o.getZ());
                if (col == null) {
                    continue;
                }
                int[] codes = col.codes();
                for (int i = 0; i < codes.length; i++) {
                    // The shell and the open air only. Dressing (chests, barrels, spawners, props) is left as it is:
                    // another mod may have made it its own, as Lootr does with every chest that has a loot table.
                    if (codes[i] == 0 || !Blueprint.part(codes[i]).shell() && Blueprint.part(codes[i]) != com.sablednah.crawlspace.build.Part.AIR) {
                        continue;
                    }
                    pos.set(x, o.getY() + col.y0() + i, z);
                    if (!box.isInside(pos)) {
                        continue;
                    }
                    BlockState want = site.state(built, codes[i], pos);
                    BlockState now = level.getBlockState(pos);
                    if (now.getBlock() == want.getBlock()) {
                        continue;
                    }
                    level.setBlock(pos, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    fixed++;
                }
            }
        }
        if (fixed > 0) {
            CrawlSpace.LOGGER.debug("CrawlSpace put right {} block(s) in chunk {} of the dungeon at {}", fixed, chunk, o);
        }
    }
}
