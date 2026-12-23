package com.sablednah.crawlspace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A gelatinous cube does not split. */
@Mixin(AbstractCubeMob.class)
public abstract class SlimeMixin {

    @ModifyExpressionValue(method = "remove", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/cubemob/AbstractCubeMob;isDeadOrDying()Z"))
    private boolean crawlspace$split(boolean dying) {
        return dying && !FabricEvents.refuseSplit((AbstractCubeMob) (Object) this);
    }
}
