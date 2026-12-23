package com.sablednah.crawlspace.fabric;

import com.sablednah.crawlspace.fabric.event.EntityMobGriefingEvent;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * NeoForge's {@code EntityMobGriefingEvent}. NeoForge patches every place in vanilla that reads the mobGriefing rule
 * for a mob, some thirty of them, to say which mob is asking. Here the mob being ticked is remembered instead, and
 * the rule itself is what is asked: same answer, and a mod's own mob goals are covered too.
 */
public final class Griefing {

    /** Whoever is ticking on the server thread now: a projectile counts as its owner. */
    private static Entity acting;

    private Griefing() {
    }

    /** Runs an entity's tick. Nested, for a passenger ticked by its vehicle. */
    public static void during(Entity entity, Runnable tick) {
        Entity outer = acting;
        acting = entity instanceof Projectile p ? p.getOwner() : entity;
        try {
            tick.run();
        } finally {
            acting = outer;
        }
    }

    /** The mobGriefing rule has been read as true: is it so for this mob? */
    public static boolean allowed() {
        Entity e = acting;
        return e == null || EntityMobGriefingEvent.BUS.post(new EntityMobGriefingEvent(e, true)).canGrief();
    }
}
