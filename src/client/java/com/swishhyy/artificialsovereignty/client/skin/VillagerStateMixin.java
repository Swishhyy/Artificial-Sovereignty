package com.swishhyy.artificialsovereignty.client.skin;

import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(VillagerRenderState.class)
public abstract class VillagerStateMixin implements SovereignRenderState {
    @Unique private CitizenAppearance.Skin sovereignty$skin;
    @Override public void sovereignty$skin(CitizenAppearance.Skin skin) { sovereignty$skin = skin; }
    @Override public CitizenAppearance.Skin sovereignty$skin() { return sovereignty$skin; }
}
