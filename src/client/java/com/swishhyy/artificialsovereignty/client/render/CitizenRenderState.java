package com.swishhyy.artificialsovereignty.client.render;

import com.swishhyy.artificialsovereignty.client.skin.CitizenAppearance;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** A citizen's humanoid pose plus the skin chosen for it this frame. */
public class CitizenRenderState extends HumanoidRenderState {
    public CitizenAppearance.Skin skin;
}
