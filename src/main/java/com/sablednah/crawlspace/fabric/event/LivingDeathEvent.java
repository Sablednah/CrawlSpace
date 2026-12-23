package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Something is about to die: before its drops, which Fabric API's AFTER_DEATH is not. */
public final class LivingDeathEvent extends Event {

    public static final Bus<LivingDeathEvent> BUS = new Bus<>();
    private final LivingEntity entity;
    private final DamageSource source;

    public LivingDeathEvent(LivingEntity entity, DamageSource source) {
        this.entity = entity;
        this.source = source;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public DamageSource getSource() {
        return source;
    }
}
