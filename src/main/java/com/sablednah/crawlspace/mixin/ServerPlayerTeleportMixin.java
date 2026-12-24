package com.sablednah.crawlspace.mixin;

import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** {@link EntityTeleportMixin} for players, who have their own. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerTeleportMixin {

    @Inject(method = "changeDimension", at = @At("HEAD"), cancellable = true)
    private void crawlspace$travel(DimensionTransition to, CallbackInfoReturnable<Entity> cir) {
        if (FabricEvents.refuseTravel((ServerPlayer) (Object) this, to.newLevel())) {
            cir.setReturnValue(null);
        }
    }
}
