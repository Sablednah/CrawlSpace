package com.sablednah.crawlspace.mixin;

import com.sablednah.crawlspace.fabric.FabricEvents;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A chunk just generated, for Restamp. Fabric API's CHUNK_LOAD on 1.20.1 does not say whether a chunk is new (later
 * ones have CHUNK_GENERATE). This is the same lambda it uses, where a chunk read from disk comes in as an imposter.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {

    @Inject(method = "method_17227", at = @At("TAIL"))
    private void crawlspace$generated(ChunkHolder holder, ChunkAccess proto, CallbackInfoReturnable<ChunkAccess> cir) {
        if (!(proto instanceof ImposterProtoChunk) && cir.getReturnValue() instanceof LevelChunk chunk) {
            FabricEvents.newChunk(chunk.getLevel(), chunk);
        }
    }
}
