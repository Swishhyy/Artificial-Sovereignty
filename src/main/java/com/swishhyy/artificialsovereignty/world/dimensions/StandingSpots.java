package com.swishhyy.artificialsovereignty.world.dimensions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Standing spots for travel in any dimension. Under a ceiling (the nether's bedrock roof) the heightmap
 * names the roof, so the search looks for a floor near the traveller's own height instead; over the void
 * (the End) a column without ground has no spot. Callers only pass entity-ticking (loaded) columns.
 */
public final class StandingSpots {
    /** Vertical search window under a ceiling, relative to the traveller's feet. */
    static final int SEARCH_UP = 8;
    static final int SEARCH_DOWN = 16;

    private StandingSpots() {}

    /** Feet position in the column nearest the reference height, or null when there is nowhere to stand. */
    public static BlockPos find(ServerLevel level, int x, int z, int nearY) {
        if (!level.dimensionType().hasCeiling()) {
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            return top <= level.getMinY() ? null : new BlockPos(x, top, z);
        }
        for (int offset = 0; offset <= Math.max(SEARCH_UP, SEARCH_DOWN); offset++) {
            if (offset <= SEARCH_DOWN && standable(level, new BlockPos(x, nearY - offset, z))) return new BlockPos(x, nearY - offset, z);
            if (offset > 0 && offset <= SEARCH_UP && standable(level, new BlockPos(x, nearY + offset, z))) return new BlockPos(x, nearY + offset, z);
        }
        return null;
    }

    /** Two blocks of fluid-free room on a sturdy floor. */
    static boolean standable(ServerLevel level, BlockPos feet) {
        if (level.isOutsideBuildHeight(feet.below()) || level.isOutsideBuildHeight(feet.above())) return false;
        var floor = level.getBlockState(feet.below());
        return floor.isFaceSturdy(level, feet.below(), Direction.UP) && room(level, feet) && room(level, feet.above());
    }

    private static boolean room(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }
}
