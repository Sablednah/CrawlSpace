package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.entity.LivingEntity;

/** A mob is choosing whom to attack, by goal ({@code Mob.setTarget}) or by brain ({@code StartAttacking}). */
public final class LivingChangeTargetEvent extends Event {

    public static final Bus<LivingChangeTargetEvent> BUS = new Bus<>();
    private final LivingEntity entity;
    private final LivingEntity target;

    public LivingChangeTargetEvent(LivingEntity entity, LivingEntity target) {
        this.entity = entity;
        this.target = target;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    /** Null when it is giving up. */
    public LivingEntity getNewAboutToBeSetTarget() {
        return target;
    }
}
