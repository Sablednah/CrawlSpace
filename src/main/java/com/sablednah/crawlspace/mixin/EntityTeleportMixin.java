package com.sablednah.crawlspace.mixin;

import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A puzzle room's void is an end portal, for its look, and must send nothing to the End. */
@Mixin(Entity.class)
public abstract class EntityTeleportMixin {

    @Inject(method = "changeDimension", at = @At("HEAD"), cancellable = true)
    private void crawlspace$travel(DimensionTransition to, CallbackInfoReturnable<Entity> cir) {
        if (FabricEvents.refuseTravel((Entity) (Object) this, to.newLevel())) {
            cir.setReturnValue(null);
        }
    }
}
