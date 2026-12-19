package com.swishhyy.artificialsovereignty.world.settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Read-only survey of the loaded blocks around a scouting King: what it could see standing there.
 * Never changes the world and never reads unloaded chunks.
 */
final class SiteSurvey {
    static final int HORIZONTAL = 8;
    static final int VERTICAL = 4;
    /** Surface samples for relief are taken every this many blocks across the survey square. */
    static final int RELIEF_STEP = 4;

    private SiteSurvey() {}

    static SettlementRecord.Candidate survey(ServerLevel level, BlockPos center, String crowded, long day) {
        var site = new SettlementRecord.Candidate();
        site.x = center.getX();
        site.y = center.getY();
        site.z = center.getZ();
        site.day = day;
        site.crowded = crowded;
        site.biome = level.getBiome(center).unwrapKey().map(key -> key.identifier().getPath()).orElse("unknown");
        site.ground = SpawnGround.find(level, center.getX(), center.getZ()) != null;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-HORIZONTAL, -VERTICAL, -HORIZONTAL),
                center.offset(HORIZONTAL, VERTICAL, HORIZONTAL))) {
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.is(BlockTags.LOGS)) site.logs++;
            else if (state.getFluidState().is(FluidTags.WATER)) site.water++;
            else if (state.is(BlockTags.BASE_STONE_OVERWORLD)) site.stone++;
        }
        site.relief = relief(level, center);
        return site;
    }

    /** Highest minus lowest loaded surface in the survey square. */
    private static int relief(ServerLevel level, BlockPos center) {
        int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
        for (int dx = -HORIZONTAL; dx <= HORIZONTAL; dx += RELIEF_STEP)
            for (int dz = -HORIZONTAL; dz <= HORIZONTAL; dz += RELIEF_STEP) {
                int x = center.getX() + dx, z = center.getZ() + dz;
                if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                lowest = Math.min(lowest, y);
                highest = Math.max(highest, y);
            }
        return highest < lowest ? 0 : highest - lowest;
    }
}
