package com.sablednah.crawlspace.mixin;

import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whom a mob attacks, chosen by goal. Brains choose in {@link StartAttackingMixin}; NeoForge's one event is both. */
@Mixin(Mob.class)
public abstract class MobTargetMixin {

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void crawlspace$target(LivingEntity target, CallbackInfo ci) {
        if (FabricEvents.refuseTarget((Mob) (Object) this, target)) {
            ci.cancel();
        }
    }
}
