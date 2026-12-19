package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/**
 * Citizen edits allowed outside the kingdom's own claim by dimensions.json: blocks in other dimensions under the
 * outpost rule, and end portal frames. The caller still applies the world-edit switch, protected areas and other claims.
 */
public final class ForeignEdits {
    private ForeignEdits() {}

    public static boolean allows(KingdomState state, ServerLevel level, BlockPos pos) {
        DimensionSettings settings = DimensionSettings.active();
        String dimension = Portals.dimension(level);
        if (!dimension.equals(state.kingDimension))
            return settings.allowsForeignEdit(state.portals(), dimension, pos.getX(), pos.getZ());
        return settings.endPortalFrames() && GatheringSupport.loaded(level, pos) && level.getBlockState(pos).is(Blocks.END_PORTAL_FRAME);
    }
}
