package com.sablednah.crawlspace.fabric.event;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** An entity is about to be sent to a dimension (through a portal, or a dungeon's void). */
public final class EntityTravelToDimensionEvent extends Event {

    public static final Bus<EntityTravelToDimensionEvent> BUS = new Bus<>();
    private final Entity entity;
    private final ResourceKey<Level> dimension;

    public EntityTravelToDimensionEvent(Entity entity, ResourceKey<Level> dimension) {
        this.entity = entity;
        this.dimension = dimension;
    }

    public Entity getEntity() {
        return entity;
    }

    public ResourceKey<Level> getDimension() {
        return dimension;
    }
}
