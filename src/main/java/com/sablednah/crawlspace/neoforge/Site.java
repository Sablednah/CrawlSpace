package com.sablednah.crawlspace.neoforge;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntBinaryOperator;

import com.sablednah.crawlspace.build.Blueprint;
import com.sablednah.crawlspace.build.Blueprinter;
import com.sablednah.crawlspace.build.Part;
import com.sablednah.crawlspace.plan.DungeonPlan;
import com.sablednah.crawlspace.plan.Planner;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One dungeon in a world: everything needed to rebuild its plan and blueprint
 * exactly. The command and worldgen both make these; worldgen saves one in its
 * structure piece.
 *
 * <p><b>The plan is regenerated from the seed, not saved.</b> A saved plan
 * would be several hundred kilobytes per dungeon in one chunk's data. The
 * price is that a planner change between versions moves the parts of a
 * dungeon not yet generated: {@code planner} records the version that planned
 * it, and a mismatch is logged.</p>
 *
 * @param top    blocks from the ground at the tower down to level 0's floor
 * @param style  how the entrance tower is dressed (see {@code Palettes})
 * @param origin the ground at the tower's centre
 * @param type   its kind of dungeon (DungeonTypes); "classic" for one made before there were types
 * @param themes the themes it was planned with, as DungeonTypes.snapshot wrote them; null for the built-in ones
 */
public record Site(long seed, int levels, int top, String style, BlockPos origin, int planner, String type, String themes) {

    /** Bump whenever a planner or blueprint change would alter an existing seed's dungeon. */
    public static final int PLANNER_VERSION = 27; // 2: stairs with landings; 3: dressing, encounters, loot; 5: puzzle rooms;
                                                 // 6: portcullises and the layout push; 7: feelings;
                                                 // 8: more kinds of trap; 9: vaults; 10: ice boards;
                                                 // 11: ordered kills; 12: shrine altars, the rumour lectern;
                                                 // 13: trap tells; 14: door previews, the finale's altar;
                                                 // 15: teleport mazes; 16: survival rooms;
                                                 // 17: the thing you should not touch; 18: false lairs;
                                                 // 19: the gelatinous cube; 20: token vaults;
                                                 // 21: objective rooms; 22: their second jobs; 23: a planned room for them; 24: slab steps, a shallower fountain, a hidden way out, a basin
                                                 // 25: objective set pieces (statues, the firechasm bridge), taller objective rooms
                                                 // 26: puzzle rooms on nearly every level, any shape but caves, sometimes two
                                                 // 27: 7-square ice boards with pillars; the tomb lid its own part

    /**
     * A plan and its blueprint, built once and shared by every chunk that asks.
     *
     * @param buriedTop the highest block, relative to the origin, outside the tower's columns
     */
    public record Built(DungeonPlan plan, Blueprint blueprint, int buriedTop) {
        Built(DungeonPlan plan, Blueprint blueprint) {
            this(plan, blueprint, buriedTop(blueprint));
        }

        private static int buriedTop(Blueprint bp) {
            int[] top = {Integer.MIN_VALUE};
            bp.forEachColumn(c -> {
                if (!towerColumn(c.x(), c.z())) {
                    for (int i = c.codes().length - 1; i >= 0; i--) {
                        if (c.codes()[i] != 0) {
                            top[0] = Math.max(top[0], c.y0() + i);
                            break;
                        }
                    }
                }
            });
            return top[0];
        }
    }

    /** Half the tower's width: columns this close to the origin belong to the tower's piece. */
    public static final int TOWER_REACH = com.sablednah.crawlspace.build.Towers.REACH;

    /** Whether a blueprint column belongs to the tower (and the stair under it) rather than the buried levels. */
    public static boolean towerColumn(int x, int z) {
        return Math.abs(x) <= TOWER_REACH && Math.abs(z) <= TOWER_REACH;
    }

    /**
     * Plans and blueprints, built once and shared by every thread that asks.
     *
     * <p><b>No lock is held while anything is built.</b> This used to be a
     * synchronized LRU of six, and both the server thread and every worldgen
     * thread took that one lock for the whole of a plan and blueprint (a few
     * hundred ms each, and 43 s once under load). So the server waited on a
     * worldgen thread building some other dungeon, and after a restart the
     * first tick that touched a dungeon replanned it in full. Each dungeon now
     * has its own future: the first asker builds it and later askers wait on
     * that one future, never on each other's. The server thread asks through
     * {@link #ready()}, which never builds and never waits.</p>
     *
     * <p>Keyed by the site itself (a record, so equal fields are equal keys):
     * this is asked many times a tick, and a string key cost an allocation
     * each time.</p>
     *
     * <p>A slot is dropped only once it is finished and has not been asked for
     * in {@link #IDLE_NANOS}: a dungeon with a player in it is asked for every
     * tick, so it is never planned again while anyone is there.</p>
     */
    private static final ConcurrentHashMap<Site, Slot> CACHE = new ConcurrentHashMap<>();
    /** Slots kept however long they sit unused: about 7.6 MB each for a six-level dungeon. */
    private static final int KEEP = 8;
    /**
     * Never more finished slots than this, used lately or not. A pregenerator
     * on C2ME starts a dungeon or two a second, each "in use" while its chunks
     * generate, and the idle rule alone would hold a minute of them: half a
     * gigabyte. Dropping a slot in use costs only a replan on a worker; the
     * server thread never waits for one.
     */
    private static final int HARD_CAP = 24;
    private static final long IDLE_NANOS = 60_000_000_000L;

    private static final class Slot {
        final CompletableFuture<Built> future = new CompletableFuture<>();
        /** Claimed by whichever thread builds it: a planner thread, or a thread that needs it sooner. */
        final java.util.concurrent.atomic.AtomicBoolean started = new java.util.concurrent.atomic.AtomicBoolean();
        volatile long used = System.nanoTime();
    }

    /** Builds a dungeon the server thread asked about, off the server thread. */
    private static final ExecutorService PLANNERS = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "CrawlSpace planner");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    /**
     * The deepest site that fits: as many levels as wanted, fewer if the
     * ground dips or the world's floor is near, or null if not even
     * {@code minLevels} fit.
     *
     * @param surface the ground at (x, z) relative to the origin's
     */
    public static Site fit(long seed, int wanted, int minLevels, BlockPos origin, IntBinaryOperator surface,
            int worldMinY, String style) {
        return fit(seed, wanted, minLevels, origin, surface, worldMinY, style, DungeonTypes.CLASSIC,
                com.sablednah.crawlspace.plan.Theme.BY_DEPTH);
    }

    /** As above, for a dungeon of {@code type}, its levels themed from {@code byDepth}. */
    public static Site fit(long seed, int wanted, int minLevels, BlockPos origin, IntBinaryOperator surface,
            int worldMinY, String style, String type, java.util.List<com.sablednah.crawlspace.plan.Theme> byDepth) {
        String themes = DungeonTypes.snapshot(byDepth);
        for (int n = wanted; n >= minLevels; n--) {
            // The levels cannot be shallower than this whatever the ground does, so a count that fails it would
            // be planned only to be thrown away (a plan is a few hundred ms). Same answer, fewer plans.
            if (origin.getY() - DungeonPlan.MIN_TOP - (n - 1) * Planner.LEVEL_SPACING - Blueprinter.BELOW < worldMinY + 6) {
                continue;
            }
            DungeonPlan plan = Planner.plan(seed, n, byDepth);
            int top = Blueprinter.requiredTop(plan, surface);
            // The lowest block is level n-1's floor block, 3 under its lowest floor; keep it clear of the bedrock layers.
            int lowest = origin.getY() - top - (n - 1) * plan.levelSpacing() - Blueprinter.BELOW;
            if (lowest >= worldMinY + 6) {
                Site site = new Site(seed, n, top, style, origin, PLANNER_VERSION, type, themes);
                // The plan is in hand, so keep it: the pieces need the blueprint next. Built only if nobody has it.
                Slot slot = new Slot();
                slot.started.set(true);
                Slot had = CACHE.putIfAbsent(site, slot);
                if (had == null) {
                    site.build(slot, plan.withTop(top));
                    trim();
                } else {
                    slot = had;
                }
                // A plan whose blueprint could not be built is no dungeon: say so here, where the caller expects
                // a null, rather than let the piece's constructor rethrow it and crash the chunk.
                if (slot.future.isDone() && slot.future.isCompletedExceptionally()) {
                    return null;
                }
                return site;
            }
        }
        return null;
    }

    /**
     * This dungeon's plan and blueprint, built on this thread if nobody has
     * started it, or waited for if another thread has. For worldgen and
     * operator commands; <b>the server thread's per-tick paths use
     * {@link #ready()}</b>, so a dungeon nobody has planned yet never stalls a
     * tick.
     */
    public Built built() {
        Site key = this;
        Slot slot = CACHE.get(key);
        if (slot == null) {
            Slot mine = new Slot();
            slot = CACHE.putIfAbsent(key, mine);
            if (slot == null) {
                slot = mine;
            }
        }
        slot.used = System.nanoTime();
        // Nobody has started it (or it is only queued for a planner thread): build it here rather than wait in line.
        if (slot.started.compareAndSet(false, true)) {
            build(slot, null);
            trim();
        }
        try {
            return slot.future.join();
        } catch (java.util.concurrent.CompletionException e) {
            // Planning is deterministic, so a failure is kept (and logged once) rather than retried every tick.
            throw e.getCause() instanceof RuntimeException r ? r : e;
        }
    }

    /**
     * This dungeon's plan and blueprint if they are built, or null while they
     * are not, in which case building starts on a planner thread. Never
     * blocks, so it is the one the server thread asks per tick: a dungeon
     * that is not ready is left alone that tick (no protection, triggers or
     * restamping) and is ready a moment later.
     */
    public Built ready() {
        Site key = this;
        Slot slot = CACHE.get(key);
        if (slot == null) {
            Slot mine = new Slot();
            slot = CACHE.putIfAbsent(key, mine);
            if (slot == null) {
                PLANNERS.execute(() -> {
                    if (mine.started.compareAndSet(false, true)) {
                        build(mine, null);
                        trim();
                    }
                });
                return null;
            }
        }
        slot.used = System.nanoTime();
        if (!slot.future.isDone()) {
            return null;
        }
        return slot.future.isCompletedExceptionally() ? null : slot.future.join();
    }

    /** Whether this dungeon's plan was tried and could not be built (it never will be: planning is deterministic). */
    public boolean failed() {
        Slot slot = CACHE.get(this);
        return slot != null && slot.future.isCompletedExceptionally();
    }

    /** Fills a slot: from {@code plan} when one is in hand, else planned from the seed. Never throws. */
    private void build(Slot slot, DungeonPlan plan) {
        try {
            DungeonPlan p = plan != null ? plan : Planner.plan(seed, levels, DungeonTypes.restore(themes)).withTop(top);
            slot.future.complete(new Built(p, Blueprinter.blueprint(p, style).compact()));
        } catch (Throwable t) {
            com.sablednah.crawlspace.CrawlSpace.LOGGER.warn("CrawlSpace could not plan the dungeon at {}: {}", origin, t.toString());
            slot.future.completeExceptionally(t);
        }
    }

    /** Drops finished slots nobody has asked for lately, oldest first, down to {@link #KEEP}. */
    private static void trim() {
        if (CACHE.size() <= KEEP) {
            return;
        }
        long now = System.nanoTime();
        java.util.List<Map.Entry<Site, Slot>> idle = new java.util.ArrayList<>();
        for (Map.Entry<Site, Slot> e : CACHE.entrySet()) {
            Slot s = e.getValue();
            if (s.future.isDone() && now - s.used > IDLE_NANOS) {
                idle.add(e);
            }
        }
        idle.sort(java.util.Comparator.comparingLong(e -> e.getValue().used));
        for (int i = 0; i < idle.size() && CACHE.size() > KEEP; i++) {
            CACHE.remove(idle.get(i).getKey(), idle.get(i).getValue());
        }
        if (CACHE.size() > HARD_CAP) {
            java.util.List<Map.Entry<Site, Slot>> done = new java.util.ArrayList<>();
            for (Map.Entry<Site, Slot> e : CACHE.entrySet()) {
                if (e.getValue().future.isDone()) {
                    done.add(e);
                }
            }
            done.sort(java.util.Comparator.comparingLong(e -> e.getValue().used));
            for (int i = 0; i < done.size() && CACHE.size() > HARD_CAP; i++) {
                CACHE.remove(done.get(i).getKey(), done.get(i).getValue());
            }
        }
    }

    /** The block a blueprint code stands for at a world position. */
    public BlockState state(Built built, int code, BlockPos pos) {
        Part part = Blueprint.part(code);
        if (part == Part.OBJ_STATUE || part == Part.OBJ_LID || part == Part.EXIT_FRAME) {
            String s = built.blueprint().statueAt(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ());
            if (s != null) {
                return StatueBlocks.state(s, part != Part.EXIT_FRAME ? Blueprint.facing(code) : 0);
            }
        }
        int li = Math.max(0, Blueprint.level(code));
        String theme = built.plan().levels().get(Math.min(li, built.plan().levels().size() - 1)).theme.name();
        return Palettes.state(theme, style, part, Blueprint.facing(code), pos.getX(), pos.getY(), pos.getZ());
    }

    /**
     * After a block is set: chests and barrels get their loot table, spawners
     * their monster. Loot tiers run one per two levels; a hoard is a tier
     * richer.
     */
    public void afterPlace(Built built, net.minecraft.world.level.LevelAccessor level, BlockPos pos, int code,
            net.minecraft.util.RandomSource random) {
        Part part = Blueprint.part(code);
        int li = Math.max(0, Blueprint.level(code));
        // A dark level's loot is a tier better: the dark is the price.
        boolean dark = built.plan().levels().get(Math.min(li, built.plan().levels().size() - 1)).feeling == com.sablednah.crawlspace.plan.Feeling.DARK;
        int tier = Math.min(5, 1 + li / 2 + (dark ? 1 : 0));
        String table = tableFor(built, code);
        if (part == Part.RUMOURS && level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.LecternBlockEntity lectern) {
            lectern.setBook(Rumours.book(this, built));
            return;
        }
        if (part == Part.KEY_CHEST && level.getBlockEntity(pos) instanceof net.minecraft.world.Container chest) {
            // Only the key, and no loot table: a per-player loot mod (Lootr) takes over containers that have
            // one, and the key must stay a real item in a plain chest that everyone shares.
            String theme = built.plan().levels().get(Math.min(li, built.plan().levels().size() - 1)).theme.name();
            chest.setItem(13, Keys.make(this, li, theme));
        } else if (table != null) {
            net.minecraft.world.RandomizableContainer.setBlockEntityLootTable(level, random, pos,
                    net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                            net.minecraft.resources.ResourceLocation.parse(table)));
        } else if (part == Part.SPAWNER
                && level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity spawner) {
            String theme = built.plan().levels().get(Math.min(li, built.plan().levels().size() - 1)).theme.name();
            spawner.setEntityId(Bestiary.common(theme, random), random);
        }
    }

    /** The loot table a container of this code is filled from, or null. A dark level's loot is a tier better. */
    static String tableFor(Built built, int code) {
        return tableFor(built, code, 0);
    }

    /**
     * As above, as a full table id, with {@code boost} tiers more (a replay
     * tablet's loot boon) for chests and hoards. The level's theme may name its
     * own tables (ThemeLoot).
     */
    static String tableFor(Built built, int code, int boost) {
        Part part = Blueprint.part(code);
        int li = Math.max(0, Blueprint.level(code));
        com.sablednah.crawlspace.plan.LevelPlan lp = built.plan().levels().get(Math.min(li, built.plan().levels().size() - 1));
        boolean dark = lp.feeling == com.sablednah.crawlspace.plan.Feeling.DARK;
        int tier = Math.min(5, 1 + li / 2 + (dark ? 1 : 0) + boost);
        String theme = lp.theme.name();
        return switch (part) {
            case CHEST -> ThemeLoot.chest(theme, tier);
            case HOARD_CHEST -> ThemeLoot.hoard(theme, tier);
            case BARREL -> ThemeLoot.supplies(theme);
            default -> null;
        };
    }

    /** Whether a world position is inside this dungeon's footprint, tower included. */
    public boolean contains(BlockPos pos) {
        int r = com.sablednah.crawlspace.plan.LevelPlan.RADIUS;
        return Math.abs(pos.getX() - origin.getX()) <= r && Math.abs(pos.getZ() - origin.getZ()) <= r
                && pos.getY() >= bottomY() && pos.getY() <= origin.getY() + Blueprinter.TOP;
    }

    /** The lowest block the dungeon sets, in world y. */
    public int bottomY() {
        return origin.getY() - top - (levels - 1) * Planner.LEVEL_SPACING - Blueprinter.BELOW;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putLong("seed", seed);
        t.putInt("levels", levels);
        t.putInt("top", top);
        t.putString("style", style);
        t.putInt("x", origin.getX());
        t.putInt("y", origin.getY());
        t.putInt("z", origin.getZ());
        t.putInt("planner", planner);
        t.putString("type", type);
        if (themes != null) {
            t.putString("themes", themes);
        }
        return t;
    }

    public static Site load(CompoundTag t) {
        return new Site(t.getLong("seed"), (t.contains("levels") ? t.getInt("levels") : 1), (t.contains("top") ? t.getInt("top") : DungeonPlan.MIN_TOP),
                (t.contains("style") ? t.getString("style") : "stone"),
                new BlockPos(t.getInt("x"), t.getInt("y"), t.getInt("z")), t.getInt("planner"),
                (t.contains("type") ? t.getString("type") : DungeonTypes.CLASSIC), (t.contains("themes") ? t.getString("themes") : null));
    }
}
