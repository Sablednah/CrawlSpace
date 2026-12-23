package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** An entity is in the world: new, or loaded with its chunk. */
public final class EntityJoinLevelEvent extends Event {

    public static final Bus<EntityJoinLevelEvent> BUS = new Bus<>();
    private final Entity entity;
    private final Level level;

    public EntityJoinLevelEvent(Entity entity, Level level) {
        this.entity = entity;
        this.level = level;
    }

    public Entity getEntity() {
        return entity;
    }

    public Level getLevel() {
        return level;
    }
}
