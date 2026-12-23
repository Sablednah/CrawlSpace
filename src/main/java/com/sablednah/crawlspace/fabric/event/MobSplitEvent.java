package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.entity.Mob;

/** A slime is about to split. */
public final class MobSplitEvent extends Event {

    public static final Bus<MobSplitEvent> BUS = new Bus<>();
    private final Mob parent;

    public MobSplitEvent(Mob parent) {
        this.parent = parent;
    }

    public Mob getParent() {
        return parent;
    }
}
