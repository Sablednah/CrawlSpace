package com.sablednah.crawlspace.mixin;

import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pistons cannot move a dungeon's shell. Both places are the ones NeoForge asks at. */
@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {

    @Inject(method = "triggerEvent", cancellable = true, at = @At(value = "INVOKE", ordinal = 0, target =
            "Lnet/minecraft/world/level/block/piston/PistonBaseBlock;moveBlocks(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Z"))
    private void crawlspace$push(BlockState state, Level level, BlockPos pos, int id, int param, CallbackInfoReturnable<Boolean> cir) {
        if (FabricEvents.refusePiston(level, pos, state.getValue(DirectionalBlock.FACING), true)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "triggerEvent", cancellable = true, at = @At(value = "INVOKE", ordinal = 0, target =
            "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private void crawlspace$pull(BlockState state, Level level, BlockPos pos, int id, int param, CallbackInfoReturnable<Boolean> cir) {
        if (FabricEvents.refusePiston(level, pos, state.getValue(DirectionalBlock.FACING), false)) {
            cir.setReturnValue(false);
        }
    }
}
