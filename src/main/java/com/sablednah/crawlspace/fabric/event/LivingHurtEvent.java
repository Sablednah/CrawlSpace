package com.sablednah.crawlspace.fabric.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Damage that nothing has refused: change the amount. Forge asks this after shields; here it follows {@link LivingAttackEvent} at once. */
public final class LivingHurtEvent extends Event {

    public static final Bus<LivingHurtEvent> BUS = new Bus<>();
    private final LivingEntity entity;
    private final DamageSource source;
    private float amount;

    public LivingHurtEvent(LivingEntity entity, DamageSource source, float amount) {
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
