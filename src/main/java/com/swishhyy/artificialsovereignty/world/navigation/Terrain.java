package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Loaded-only terrain reads for navigation. Never reads a position whose chunk is not loaded. */
final class Terrain {
    static final int MAX_SAFE_DROP = 3;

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

    /** Why standing at feet would be unsafe, or null if it is safe. */
    static String hazard(ServerLevel level, BlockPos feet) {
        for (BlockPos probe : new BlockPos[] {feet, feet.above(), feet.below()}) {
            if (!level.hasChunkAt(probe)) return "unloaded terrain";
            String id = blockId(level, probe);
            if (FeatureKind.isDangerous(id)) return id;
        }
        int air = 0;
        while (air <= MAX_SAFE_DROP && level.hasChunkAt(feet.below(air + 1)) && level.getBlockState(feet.below(air + 1)).isAir()) air++;
        return air > MAX_SAFE_DROP ? "a drop of more than " + MAX_SAFE_DROP + " blocks" : null;
    }
}
