package com.sablednah.crawlspace.mixin;

import java.util.List;

import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Explosions break a dungeon's dressing and not its shell. The list is edited before vanilla uses it. */
@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {

    @Inject(method = "calculateExplodedPositions", at = @At("RETURN"))
    private void crawlspace$spare(CallbackInfoReturnable<List<BlockPos>> cir) {
        FabricEvents.explosion(((ServerExplosion) (Object) this).level(), cir.getReturnValue());
    }
}
