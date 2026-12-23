package com.sablednah.crawlspace.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** No natural monsters in a dungeon, and its spawners work in the light. */
@Mixin(SpawnPlacements.class)
public abstract class SpawnPlacementsMixin {

    @ModifyReturnValue(method = "checkSpawnRules", at = @At("RETURN"))
    private static boolean crawlspace$placement(boolean vanilla, EntityType<?> type, ServerLevelAccessor level, EntitySpawnReason reason,
            BlockPos pos, RandomSource random) {
        return FabricEvents.spawnPlacement(type, level, reason, pos, vanilla);
    }
}
