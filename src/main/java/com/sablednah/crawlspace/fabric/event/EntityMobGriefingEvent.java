package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.entity.Entity;

/** Whether this mob may change blocks, asked wherever vanilla reads the mobGriefing rule while the mob acts. */
public final class EntityMobGriefingEvent extends Event {

    public static final Bus<EntityMobGriefingEvent> BUS = new Bus<>();
    private final Entity entity;
    private boolean canGrief;

    public EntityMobGriefingEvent(Entity entity, boolean canGrief) {
        this.entity = entity;
        this.canGrief = canGrief;
    }

    public Entity getEntity() {
        return entity;
    }

    public boolean canGrief() {
        return canGrief;
    }

    public void setResult(Result result) {
        canGrief = result == Result.DEFAULT ? canGrief : result == Result.ALLOW;
    }
}
