package com.swishhyy.artificialsovereignty.client.skin;

import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import java.util.UUID;

@Mixin(VillagerRenderState.class)
public abstract class VillagerStateMixin implements SovereignRenderState {
    @Unique private UUID sovereignty$uuid;
    @Unique private boolean sovereignty$king;
    @Override public void sovereignty$identity(UUID citizen, boolean royal) { sovereignty$uuid = citizen; sovereignty$king = royal; }
    @Override public UUID sovereignty$citizen() { return sovereignty$uuid; }
    @Override public boolean sovereignty$royal() { return sovereignty$king; }
}
