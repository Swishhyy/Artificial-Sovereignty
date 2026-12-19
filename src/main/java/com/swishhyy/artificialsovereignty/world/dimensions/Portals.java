package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Loaded-only portal reads and the kingdom's portal memory updates shared by the portal primitives. */
final class Portals {
    /** Citizens only learn about portals within this distance of where they stand. */
    static final double SIGHT = 16;

    private Portals() {}

    static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    static long day(ServerLevel level) {
        return level.getServer().overworld().getGameTime() / 24000L;
    }

    /** Rejects positions the citizen could not see, so coordinates cannot probe distant blocks. */
    static boolean withinSight(ActionContext context, BlockPos pos, String action) {
        if (GatheringSupport.near(context, pos, SIGHT)) return true;
        context.report().accept(action + ": " + pos.toShortString() + " is more than " + (int) SIGHT + " blocks away.");
        return false;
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

    /** Forgets a remembered portal at a loaded spot only when no portal block stands anywhere near it. */
    static void forget(ActionContext context, BlockPos pos) {
        if (!GatheringSupport.loaded(context.level(), pos)
            || nearest(context.level(), pos, PortalMemory.SAME_PORTAL_DISTANCE) != null) return;
        context.kingdom().portals().forget(dimension(context.level()), pos.getX(), pos.getY(), pos.getZ());
    }
}
