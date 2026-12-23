package com.sablednah.crawlspace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.StartAttacking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Whom a brain-driven mob (piglin, warden) attacks. From SableCraft Standards, which found that these never call
 * {@code Mob.setTarget}.
 *
 * <p>The method is the behaviour's lambda, by the name it has in the shipped game: check it with {@code javap -p} on
 * any new Minecraft version. A miss stops the server starting rather than passing quietly.</p>
 */
@Mixin(StartAttacking.class)
public abstract class StartAttackingMixin {

    @WrapOperation(method = "lambda$create$3", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;canAttack(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private static boolean crawlspace$target(Mob mob, LivingEntity target, Operation<Boolean> original) {
        return !FabricEvents.refuseTarget(mob, target) && original.call(mob, target);
    }
}
