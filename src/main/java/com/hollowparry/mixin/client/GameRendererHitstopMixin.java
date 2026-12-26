package com.hollowparry.mixin.client;

import com.hollowparry.client.ClientHitstopState;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GameRenderer.class)
public abstract class GameRendererHitstopMixin {
    @ModifyVariable(method = "renderLevel", at = @At("HEAD"), argsOnly = true)
    private DeltaTracker hollow_parry$applyHitstopFreeze(DeltaTracker original) {
        return ClientHitstopState.wrapDeltaTracker(original);
    }
}
