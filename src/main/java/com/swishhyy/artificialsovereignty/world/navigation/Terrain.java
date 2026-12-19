package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.navigation.Descent;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Loaded-only terrain reads for navigation. Never reads a position whose chunk is not loaded. */
final class Terrain {
    private Terrain() {}

    static String blockId(ServerLevel level, BlockPos pos) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
    }

    static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    static long day(ServerLevel level) {
        return level.getServer().overworld().getGameTime() / 24000L;
    }

    static Point column(BlockPos pos) {
        return new Point(pos.getX(), pos.getZ());
    }

    /** Whether entities placed in this column keep ticking, so a citizen sent there will not freeze. */
    static boolean active(ServerLevel level, Point column) {
        return level.isPositionEntityTicking(new BlockPos(column.x(), 0, column.z()));
    }

    /** Standing position on the surface of an active column, or null when the column is not active. */
    static BlockPos surface(ServerLevel level, Point column) {
        if (!active(level, column)) return null;
        return new BlockPos(column.x(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.x(), column.z()), column.z());
    }

    /** How far above and below the reference height a standing spot is searched for under a ceiling. */
    private static final int CEILING_SEARCH = 16;
    /** Like {@link #surface(ServerLevel, Point)}, but works under the nether roof and over the End void, near this height. */
    static BlockPos surface(ServerLevel level, Point column, int nearY) {
        if (!active(level, column)) return null;
        return com.swishhyy.artificialsovereignty.world.dimensions.StandingSpots.find(level, column.x(), column.z(), nearY);
    }

    /**
     * Standing position in an active column: the surface, or in a dimension with a ceiling (the Nether)
     * the free spot nearest {@code referenceY}, since its heightmap surface is the bedrock roof. Null when
     * the column is not active or has no free spot in range.
     */
    static BlockPos standing(ServerLevel level, Point column, int referenceY) {
        if (!level.dimensionType().hasCeiling()) return surface(level, column);
        if (!active(level, column)) return null;
        for (int offset = 0; offset <= CEILING_SEARCH; offset++) {
            for (int y : new int[] {referenceY - offset, referenceY + offset}) {
                BlockPos feet = new BlockPos(column.x(), y, column.z());
                if (standable(level, feet)) return feet;
            }
        }
        return null;
    }

    /** Loaded spot with room for a villager's body above a solid floor. */
    static boolean standable(ServerLevel level, BlockPos feet) {
        if (level.isOutsideBuildHeight(feet) || level.isOutsideBuildHeight(feet.above()) || !level.hasChunkAt(feet)) return false;
        return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
            && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
            && level.getBlockState(feet.below()).isSolid();
    }

    /**
     * Edge of the first drop deeper than a safe fall on the straight line between two standing spots,
     * or null if the line is safe or crosses unloaded columns (vanilla pathing then decides).
     */
    static BlockPos cliffOnLine(ServerLevel level, BlockPos from, BlockPos to) {
        int steps = Math.max(Math.abs(to.getX() - from.getX()), Math.abs(to.getZ() - from.getZ()));
        if (steps == 0) return null;
        int[] heights = new int[steps + 1];
        BlockPos[] spots = new BlockPos[steps + 1];
        int reference = from.getY();
        for (int i = 0; i <= steps; i++) {
            Point column = new Point(from.getX() + Math.round((to.getX() - from.getX()) * (float) i / steps),
                from.getZ() + Math.round((to.getZ() - from.getZ()) * (float) i / steps));
            BlockPos spot = standing(level, column, reference);
            if (spot == null) return null;
            spots[i] = spot;
            heights[i] = reference = spot.getY();
        }
        int unsafe = Descent.firstUnsafeStep(heights, Descent.SAFE_DROP);
        return unsafe < 0 ? null : spots[unsafe - 1];
    }

    /**
     * Dangerous block at the feet, head or floor of a standing spot, or null if none. Falls on the way
     * are checked by {@link #cliffOnLine} and limited by vanilla pathfinding (drops of at most 3 blocks).
     */
    static String hazard(ServerLevel level, BlockPos feet) {
        for (BlockPos probe : new BlockPos[] {feet, feet.above(), feet.below()}) {
            if (!level.hasChunkAt(probe)) return "unloaded terrain";
            String id = blockId(level, probe);
            if (FeatureKind.isDangerous(id)) return id;
        }
        return null;
    }
}
