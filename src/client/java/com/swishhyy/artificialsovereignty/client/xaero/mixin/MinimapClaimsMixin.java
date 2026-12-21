package com.swishhyy.artificialsovereignty.client.xaero.mixin;

import com.swishhyy.artificialsovereignty.client.map.XaeroMinimapClaims;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.minimap.highlight.HighlighterRegistry;

/** Xaero's Minimap has no public way to add map highlights; each session's list gets kingdom claims as it closes. */
@Mixin(value = HighlighterRegistry.class, remap = false)
public abstract class MinimapClaimsMixin {
    @Inject(method = "end", at = @At("HEAD"), require = 0)
    private void sovereignty$addClaims(CallbackInfo callback) {
        ((HighlighterRegistry) (Object) this).register(new XaeroMinimapClaims());
    }
}
