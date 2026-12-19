package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Loaded-only portal reads and the kingdom's portal memory updates shared by the portal primitives. */
final class Portals {
    private Portals() {}

    static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    static long day(ServerLevel level) {
        return level.getServer().overworld().getGameTime() / 24000L;
    }

    static boolean isPortal(ServerLevel level, BlockPos pos) {
        return GatheringSupport.loaded(level, pos) && level.getBlockState(pos).is(Blocks.NETHER_PORTAL);
    }

    /** Nearest loaded nether portal block within the cube radius, or null. */
    static BlockPos nearest(ServerLevel level, BlockPos origin, int radius) {
        BlockPos best = null;
        for (BlockPos probe : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius))) {
            if (isPortal(level, probe) && (best == null || probe.distSqr(origin) < best.distSqr(origin))) best = probe.immutable();
        }
        return best;
    }

    static void sighted(ActionContext context, BlockPos pos) {
        context.kingdom().portals().sighted(dimension(context.level()), pos.getX(), pos.getY(), pos.getZ(), day(context.level()));
    }

    static void forget(ActionContext context, BlockPos pos) {
        context.kingdom().portals().forget(dimension(context.level()), pos.getX(), pos.getY(), pos.getZ());
    }
}
