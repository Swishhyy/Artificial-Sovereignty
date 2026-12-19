package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject.Target;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;

/** Reads a project's site from real blocks. Never reads unloaded chunks: a partly unloaded site keeps its last survey. */
public final class ProjectSurvey {
    private ProjectSurvey() {}

    public static BlockPos pos(Target target) {
        return new BlockPos(target.x(), target.y(), target.z());
    }

    /** Updates the project's progress and returns true, or returns false when any position is unloaded. */
    public static boolean survey(ServerLevel level, ConstructionProject project, long day) {
        for (Target target : project.targets()) if (!GatheringSupport.loaded(level, pos(target))) return false;
        project.recordSurvey(target -> isPlaced(level, target), target -> isObstructed(level, target), day);
        return true;
    }

    /** The position holds the blueprint's block (any orientation or state of it). */
    public static boolean isPlaced(ServerLevel level, Target target) {
        BlockItem item = Sites.blockItem(target.item());
        return item != null && level.getBlockState(pos(target)).is(item.getBlock());
    }

    /** Something other than air or a replaceable block (grass, water, snow layer) is in the way. */
    public static boolean isObstructed(ServerLevel level, Target target) {
        BlockState state = level.getBlockState(pos(target));
        return !state.isAir() && !state.canBeReplaced();
    }
}
