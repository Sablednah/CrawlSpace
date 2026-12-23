package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Damage about to be dealt, before shields and armour. Cancel it, or change the amount. */
public final class LivingIncomingDamageEvent extends Event {

    public static final Bus<LivingIncomingDamageEvent> BUS = new Bus<>();
    private final LivingEntity entity;
    private final DamageSource source;
    private float amount;

    public LivingIncomingDamageEvent(LivingEntity entity, DamageSource source, float amount) {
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

    public void setAmount(float amount) {
        this.amount = amount;
    }
}
