package com.sablednah.crawlspace.build;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Every block a dungeon sets, by role, relative to its origin: (0, 0, 0) is the
 * ground at the foot of the entrance tower's door, and y = 0 is where a player
 * stands there. Positions nobody wrote stay as the world has them.
 *
 * <p>Each entry packs the {@link Part}, a facing (0 = north, 1 = east,
 * 2 = south, 3 = west) and the level whose theme dresses it.</p>
 *
 * <p>Worldgen keeps a few of these in memory, so {@link #compact()} trims each
 * column to the heights it actually uses once building is done.</p>
 */
public final class Blueprint {

    /** One column: codes from {@code y0} upwards, 0 where the world is left alone. */
    public record Column(int x, int z, int y0, int[] codes) {
    }

    public final int minY;
    public final int maxY;
    private final Map<Long, Column> columns = new HashMap<>();
    private final Map<Long, Trigger> triggers = new HashMap<>();
    private boolean compact;
    /** Per level, the cells of a finale arena's pit: no trigger, decoy or prop belongs there. */
    private final Map<Integer, java.util.Set<Long>> arenas = new HashMap<>();

    public void markArena(int level, java.util.Set<Long> cells) {
        arenas.put(level, cells);
    }

    /** Whether (x, z) on {@code level} is in a finale arena's pit; keys are (x << 32) ^ z. */
    public boolean inArena(int level, int x, int z) {
        java.util.Set<Long> a = arenas.get(level);
        return a != null && a.contains(((long) x << 32) ^ (z & 0xffffffffL));
    }

    /** Statue blocks, by position: a block state written out, as /setblock takes it. Also an exit frame's disguise. */
    private final Map<Long, String> statues = new HashMap<>();

    /** Sets a statue block: {@code state} as /setblock takes it, turned {@code turns} quarter turns clockwise. */
    public void statue(int x, int y, int z, String state, int turns, int level) {
        set(x, y, z, Part.OBJ_STATUE, turns, level);
        statues.put(Trigger.key(x, y, z), state);
    }

    /** What a hidden exit frame looks like until its job is done: part of the statue it is set in. */
    public void disguise(int x, int y, int z, String state) {
        statues.put(Trigger.key(x, y, z), state);
    }

    /** The statue block (or disguise) at a position, or null. */
    public String statueAt(int x, int y, int z) {
        return statues.get(Trigger.key(x, y, z));
    }

    public Blueprint(int minY, int maxY) {
        this.minY = minY;
        this.maxY = maxY;
    }

    public static int code(Part part, int facing, int level) {
        return ((level + 1) << 10) | (part.ordinal() << 2) | (facing & 3);
    }

    /** Part.values() copies the array on every call, and this is asked once per block when anything walks a dungeon. */
    private static final Part[] PARTS = Part.values();

    public static Part part(int code) {
        return PARTS[(code >> 2) & 0xff];
    }

    public static int facing(int code) {
        return code & 3;
    }

    public static int level(int code) {
        return (code >> 10) - 1;
    }

    static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    public void set(int x, int y, int z, Part part, int facing, int level) {
        if (compact) {
            throw new IllegalStateException("blueprint already compacted");
        }
        if (y < minY || y > maxY) {
            throw new IllegalArgumentException("y " + y + " outside " + minY + ".." + maxY);
        }
        columns.computeIfAbsent(key(x, z), k -> new Column(x, z, minY, new int[maxY - minY + 1]))
                .codes()[y - minY] = code(part, facing, level);
    }

    public void fill(int x, int z, int y0, int y1, Part part, int level) {
        for (int y = y0; y <= y1; y++) {
            set(x, y, z, part, 0, level);
        }
    }

    /** Trims every column to its lowest and highest set position. */
    public Blueprint compact() {
        if (compact) {
            return this;
        }
        for (Map.Entry<Long, Column> e : columns.entrySet()) {
            Column c = e.getValue();
            int lo = 0;
            int hi = c.codes().length - 1;
            while (lo < hi && c.codes()[lo] == 0) {
                lo++;
            }
            while (hi > lo && c.codes()[hi] == 0) {
                hi--;
            }
            e.setValue(new Column(c.x(), c.z(), c.y0() + lo, java.util.Arrays.copyOfRange(c.codes(), lo, hi + 1)));
        }
        compact = true;
        return this;
    }

    /** The code at a position, or 0 where the blueprint leaves the world alone. */
    public int get(int x, int y, int z) {
        Column c = columns.get(key(x, z));
        if (c == null) {
            return 0;
        }
        int i = y - c.y0();
        return i < 0 || i >= c.codes().length ? 0 : c.codes()[i];
    }

    public Column column(int x, int z) {
        return columns.get(key(x, z));
    }

    public int columnCount() {
        return columns.size();
    }

    public void forEachColumn(Consumer<Column> visitor) {
        columns.values().forEach(visitor);
    }

    public void addTrigger(Trigger t) {
        triggers.put(Trigger.key(t.x(), t.y(), t.z()), t);
        byKind = null;
    }

    /** Removes the trigger at a blueprint position, if any: a room rebuilt as something else loses its old ones. */
    public void removeTrigger(int x, int y, int z) {
        triggers.remove(Trigger.key(x, y, z));
        byKind = null;
    }

    /** The triggers by kind, built on first use once the blueprint is done; dropped if a trigger changes. */
    private volatile java.util.Map<Trigger.Kind, java.util.List<Trigger>> byKind;

    /**
     * The triggers of one kind. The server looks for one kind at a time,
     * several times a second per player in a dungeon, and scanning every
     * trigger for it each time was most of that cost.
     */
    public java.util.List<Trigger> triggers(Trigger.Kind kind) {
        java.util.Map<Trigger.Kind, java.util.List<Trigger>> index = byKind;
        if (index == null) {
            index = new java.util.EnumMap<>(Trigger.Kind.class);
            for (Trigger t : triggers.values()) {
                index.computeIfAbsent(t.kind(), k -> new java.util.ArrayList<>()).add(t);
            }
            byKind = index;
        }
        return index.getOrDefault(kind, java.util.List.of());
    }

    /** The triggers that wake monsters (Kind.isEncounter), from the same index. */
    public java.util.List<Trigger> encounters() {
        java.util.List<Trigger> out = new java.util.ArrayList<>();
        for (Trigger.Kind k : Trigger.Kind.values()) {
            if (k.isEncounter()) {
                out.addAll(triggers(k));
            }
        }
        return out;
    }

    /** The trigger at a blueprint position, or null. */
    public Trigger triggerAt(int x, int y, int z) {
        return triggers.get(Trigger.key(x, y, z));
    }

    public java.util.Collection<Trigger> triggers() {
        return triggers.values();
    }

    /** Positions set, by any part including air. */
    public long blockCount() {
        long n = 0;
        for (Column c : columns.values()) {
            for (int code : c.codes()) {
                if (code != 0) {
                    n++;
                }
            }
        }
        return n;
    }
}
