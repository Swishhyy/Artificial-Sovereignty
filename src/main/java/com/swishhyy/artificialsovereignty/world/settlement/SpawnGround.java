package com.swishhyy.artificialsovereignty.world.settlement;

import com.swishhyy.artificialsovereignty.world.navigation.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Where a King may stand when it spawns or founds a claim: loaded, solid, hazard-free open ground. */
public final class SpawnGround {
    private SpawnGround() {}

    /**
     * The feet position on valid surface ground in column (x, z), or null when the column offers none.
     * Dimensions with a ceiling (the Nether) offer none: their heightmap finds the bedrock roof.
     */
    public static BlockPos find(ServerLevel level, int x, int z) {
        if (level.dimensionType().hasCeiling() || !level.hasChunkAt(new BlockPos(x, 0, z))) return null;
        BlockPos feet = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        return standing(level, feet) ? feet : null;
    }

    /** Room for a villager's body above a solid floor, with no dangerous block at feet, head or floor. */
    public static boolean standing(ServerLevel level, BlockPos feet) {
        if (level.isOutsideBuildHeight(feet) || level.isOutsideBuildHeight(feet.above())) return false;
        return roomForBody(level, feet) && roomForBody(level, feet.above())
            && level.getBlockState(feet.below()).isSolid() && Terrain.hazard(level, feet) == null;
    }

    // Natural ground cover (short grass, flowers, snow layers) sits above the motion-blocking heightmap.
    static boolean roomForBody(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty();
    }
}
