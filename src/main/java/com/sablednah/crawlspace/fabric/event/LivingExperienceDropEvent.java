package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.entity.LivingEntity;

/** The experience a dead mob is worth. */
public final class LivingExperienceDropEvent extends Event {

    public static final Bus<LivingExperienceDropEvent> BUS = new Bus<>();
    private final LivingEntity entity;
    private int dropped;

    public LivingExperienceDropEvent(LivingEntity entity, int dropped) {
        this.entity = entity;
        this.dropped = dropped;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public int getDroppedExperience() {
        return dropped;
    }

    public void setDroppedExperience(int dropped) {
        this.dropped = dropped;
    }
}
