package com.sablednah.crawlspace.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.sablednah.crawlspace.fabric.Griefing;

import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Dungeon monsters never change blocks: see {@link Griefing}. */
@Mixin(GameRules.class)
public abstract class GameRulesMixin {

    @ModifyReturnValue(method = "getBoolean", at = @At("RETURN"))
    private boolean crawlspace$griefing(boolean value, GameRules.Key<GameRules.BooleanValue> rule) {
        return value && (rule != GameRules.RULE_MOBGRIEFING || Griefing.allowed());
    }
}
