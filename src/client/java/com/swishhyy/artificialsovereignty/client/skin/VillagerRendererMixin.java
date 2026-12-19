package com.swishhyy.artificialsovereignty.client.skin;

import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Uses synchronized identity in the villager name; ordinary vanilla villagers are unchanged. */
@Mixin(VillagerRenderer.class)
public abstract class VillagerRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/npc/villager/Villager;Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;F)V", at = @At("TAIL"))
    private void sovereignty$extract(Villager entity, VillagerRenderState state, float partialTick, CallbackInfo callback) {
        String name = entity.getCustomName() == null ? "" : entity.getCustomName().getString();
        ((SovereignRenderState) state).sovereignty$identity(name.startsWith("AS ") ? entity.getUUID() : null,
            name.startsWith("AS King "));
    }

    @Inject(method = "getTextureLocation(Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;)Lnet/minecraft/resources/Identifier;", at = @At("HEAD"), cancellable = true)
    private void sovereignty$texture(VillagerRenderState state, CallbackInfoReturnable<Identifier> callback) {
        SovereignRenderState identity = (SovereignRenderState) state;
        if (identity.sovereignty$royal()) callback.setReturnValue(CitizenAppearance.ROYAL);
        else if (identity.sovereignty$citizen() != null) callback.setReturnValue(CitizenAppearance.texture(identity.sovereignty$citizen()));
    }
}
