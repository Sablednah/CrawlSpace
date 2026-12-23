package com.sablednah.crawlspace.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.sablednah.crawlspace.fabric.Griefing;

import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Dungeon monsters never change blocks: see {@link Griefing}. */
@Mixin(GameRules.class)
public abstract class GameRulesMixin {

    @ModifyReturnValue(method = "get", at = @At("RETURN"))
    private Object crawlspace$griefing(Object value, GameRule<?> rule) {
        return rule == GameRules.MOB_GRIEFING && Boolean.TRUE.equals(value) && !Griefing.allowed() ? Boolean.FALSE : value;
    }
}
