package com.sablednah.crawlspace.mixin;

import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The end of a player's own tick, where the traps look at their feet. Fabric API ticks servers and worlds, not players. */
@Mixin(Player.class)
public abstract class PlayerTickMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void crawlspace$ticked(CallbackInfo ci) {
        FabricEvents.playerTicked((Player) (Object) this);
    }
}
