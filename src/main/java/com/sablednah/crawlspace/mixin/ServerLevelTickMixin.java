package com.sablednah.crawlspace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sablednah.crawlspace.fabric.Griefing;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Remembers which entity is acting, for {@link GameRulesMixin}. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelTickMixin {

    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void crawlspace$ticking(Entity entity, Operation<Void> original) {
        Griefing.during(entity, () -> original.call(entity));
    }

    @WrapOperation(method = "tickPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V"))
    private void crawlspace$riding(Entity entity, Operation<Void> original) {
        Griefing.during(entity, () -> original.call(entity));
    }
}
