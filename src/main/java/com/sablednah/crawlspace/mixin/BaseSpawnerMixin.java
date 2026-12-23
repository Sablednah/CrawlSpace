package com.sablednah.crawlspace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A dungeon's spawner ignores light, counts what it makes, and burns out. */
@Mixin(BaseSpawner.class)
public abstract class BaseSpawnerMixin {

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Mob;checkSpawnRules(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/EntitySpawnReason;)Z"))
    private boolean crawlspace$position(Mob mob, LevelAccessor accessor, EntitySpawnReason reason, Operation<Boolean> original,
            @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) BlockPos pos) {
        return FabricEvents.spawnerPosition(level, pos, mob, original.call(mob, accessor, reason));
    }

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;tryAddFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean crawlspace$made(ServerLevel level, Entity entity, Operation<Boolean> original,
            @Local(argsOnly = true) BlockPos pos) {
        FabricEvents.spawnerMade(level, pos, entity);
        return original.call(level, entity);
    }
}
