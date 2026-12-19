package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject.Target;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;
import java.util.HashSet;
import java.util.Set;

/** Reads a project's site from real blocks. Never reads unloaded chunks: a partly unloaded site keeps its last survey. */
public final class ProjectSurvey {
    /** How far above and below a column's lowest design block the ground analysis looks. */
    static final int GROUND_PROBE = 8;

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

    /**
     * Site analysis for the King: the ground height range under the footprint (highest solid non-design
     * block within GROUND_PROBE of each column's lowest design block) and how many foundation columns
     * (the lowest layer, or every column of a path) have nothing solid under them. Skipped while any column is unloaded.
     */
    public static void analyzeGround(ServerLevel level, ConstructionProject project) {
        Set<Long> design = new HashSet<>();
        for (Target target : project.targets()) design.add(pos(target).asLong());
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, gaps = 0;
        var footprint = project.footprint();
        int lowestLayer = footprint.values().stream().mapToInt(Integer::intValue).min().orElse(0);
        for (var column : footprint.entrySet()) {
            int x = (int) (column.getKey() >> 32), z = (int) (long) column.getKey(), bottom = column.getValue();
            BlockPos below = new BlockPos(x, bottom - 1, z);
            if (!GatheringSupport.loaded(level, below)) return;
            // Counted where prepare_site fills: the lowest layer of a building, every column of a path.
            if (!solid(level, below) && !design.contains(below.asLong()) && (project.path != null || bottom == lowestLayer)) gaps++;
            int ground = bottom - GROUND_PROBE;
            for (int y = bottom + GROUND_PROBE; y > bottom - GROUND_PROBE; y--) {
                BlockPos cell = new BlockPos(x, y - 1, z);
                if (!design.contains(cell.asLong()) && GatheringSupport.loaded(level, cell) && solid(level, cell)) {
                    ground = y;
                    break;
                }
            }
            min = Math.min(min, ground);
            max = Math.max(max, ground);
        }
        project.groundMin = min;
        project.groundMax = max;
        project.foundationGaps = gaps;
        project.groundSurveyed = true;
    }

    /** Not air and not replaceable (grass, water, snow layers do not count as ground). */
    public static boolean solid(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && !state.canBeReplaced();
    }

    /** The position holds the blueprint's block (any orientation or state of it). */
    public static boolean isPlaced(ServerLevel level, Target target) {
        BlockItem item = Sites.blockItem(target.item());
        return item != null && level.getBlockState(pos(target)).is(item.getBlock());
    }

    /** Something other than air or a replaceable block (grass, water, snow layer) is in the way. */
    public static boolean isObstructed(ServerLevel level, Target target) {
        return solid(level, pos(target));
    }
}
