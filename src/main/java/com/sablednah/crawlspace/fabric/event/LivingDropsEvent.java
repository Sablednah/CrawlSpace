package com.sablednah.crawlspace.fabric.event;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * What a dead mob drops. Unlike NeoForge's, {@link #getDrops()} starts empty: it holds what the handlers add, not
 * what vanilla is about to drop. Cancelled, nothing drops at all.
 */
public final class LivingDropsEvent extends Event {

    public static final Bus<LivingDropsEvent> BUS = new Bus<>();
    private final LivingEntity entity;
    private final List<ItemEntity> drops = new ArrayList<>();

    public LivingDropsEvent(LivingEntity entity) {
        this.entity = entity;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public Collection<ItemEntity> getDrops() {
        return drops;
    }
}
