package com.sablednah.crawlspace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A mob hurt, killed, and what it leaves. Fabric API's ALLOW_DAMAGE is at this same place in {@code hurt} but
 * cannot change the amount (a Wardling's sonic boom); its AFTER_DEATH comes after the drops, and a numbered monster
 * killed out of order must be known before them; it has nothing for drops or experience.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Inject(method = "hurt", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z", ordinal = 0))
    private void crawlspace$incoming(DamageSource source, float dealt, CallbackInfoReturnable<Boolean> cir,
            @Local(argsOnly = true) LocalFloatRef amount) {
        if (((LivingEntity) (Object) this).level().isClientSide()) {
            return;
        }
        float now = FabricEvents.incomingDamage((LivingEntity) (Object) this, source, amount.get());
        if (Float.isNaN(now)) {
            cir.setReturnValue(false);
        } else {
            amount.set(now);
        }
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void crawlspace$dying(DamageSource source, CallbackInfo ci) {
        if (FabricEvents.refuseDeath((LivingEntity) (Object) this, source)) {
            ci.cancel();
        }
    }

    @Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
    private void crawlspace$drops(DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level() instanceof ServerLevel level && FabricEvents.refuseDrops(level, (LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }

    @ModifyExpressionValue(method = "dropExperience", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;getExperienceReward()I"))
    private int crawlspace$experience(int amount) {
        return FabricEvents.experience((LivingEntity) (Object) this, amount);
    }
}
