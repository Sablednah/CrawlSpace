package com.sablednah.crawlspace.mixin;

import com.sablednah.crawlspace.fabric.FabricEvents;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No bridging a puzzle room's void. Fabric API's UseBlockCallback knows the block clicked and not where the new one
 * goes, so the question is asked where the block is about to be set.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {

    @Inject(method = "place", cancellable = true, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/BlockItem;placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private void crawlspace$place(BlockPlaceContext asked, CallbackInfoReturnable<InteractionResult> cir,
            @Local(ordinal = 1) BlockPlaceContext at) {
        if (FabricEvents.refusePlace(at.getLevel(), at.getClickedPos(), at.getPlayer())) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
