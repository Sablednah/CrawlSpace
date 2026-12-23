package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Damage about to be dealt, before shields and armour. Cancel it to refuse it. */
public final class LivingAttackEvent extends Event {

    public static final Bus<LivingAttackEvent> BUS = new Bus<>();
    private final LivingEntity entity;
    private final DamageSource source;
    private final float amount;

    public LivingAttackEvent(LivingEntity entity, DamageSource source, float amount) {
        this.entity = entity;
        this.source = source;
        this.amount = amount;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public DamageSource getSource() {
        return source;
    }

    public float getAmount() {
        return amount;
    }
}
