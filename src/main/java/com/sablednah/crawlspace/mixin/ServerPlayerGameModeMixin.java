package com.sablednah.crawlspace.mixin;

import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mining begun and given up. Fabric API's AttackBlockCallback says only that it began. */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {

    @Shadow
    @Final
    protected ServerPlayer player;

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true)
    private void crawlspace$leftClick(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction face, int maxY, int sequence,
            CallbackInfo ci) {
        if (FabricEvents.refuseLeftClick(player, pos, action)) {
            ci.cancel();
        }
    }
}
