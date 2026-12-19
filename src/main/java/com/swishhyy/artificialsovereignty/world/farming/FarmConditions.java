package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.FarmlandBlock;
import java.util.Map;

/** Farming conditions for check_condition, read at a remembered position or x,y,z. */
public final class FarmConditions {
    private FarmConditions() {}

    /** condition=hydrated: the farmland (or the farmland under the crop) at the position is watered. */
    public static boolean hydrated(ActionContext context, Map<String, String> args) {
        BlockPos pos = GatheringSupport.position(context, args);
        if (!GatheringSupport.loaded(context.level(), pos)) return false;
        if (!(context.level().getBlockState(pos).getBlock() instanceof FarmlandBlock)) pos = pos.below();
        return GatheringSupport.loaded(context.level(), pos) && Ripeness.hydrated(context.level(), pos);
    }

    /** condition=mature: the plant at the position can be harvested now. */
    public static boolean mature(ActionContext context, Map<String, String> args) {
        BlockPos pos = GatheringSupport.position(context, args);
        return GatheringSupport.loaded(context.level(), pos) && Ripeness.mature(context.level(), pos);
    }
}
