package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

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

    /**
     * A block that carries an entity to another dimension: the vanilla #portals tag (nether and end portals, mod
     * additions) or a configured id. End gateways are left out because they move entities within the End.
     */
    static boolean isPortal(ServerLevel level, BlockPos pos) {
        if (!GatheringSupport.loaded(level, pos)) return false;
        BlockState state = level.getBlockState(pos);
        return state.is(BlockTags.PORTALS) && !state.is(Blocks.END_GATEWAY) || !state.isAir() && DimensionSettings.active().portalBlocks()
            .contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    static boolean isNetherPortal(ServerLevel level, BlockPos pos) {
        return GatheringSupport.loaded(level, pos) && level.getBlockState(pos).is(Blocks.NETHER_PORTAL);
    }

    /** Nearest loaded portal block within the cube radius, or null. */
    static BlockPos nearest(ServerLevel level, BlockPos origin, int radius) {
        BlockPos best = null;
        for (BlockPos probe : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius))) {
            if (isPortal(level, probe) && (best == null || probe.distSqr(origin) < best.distSqr(origin))) best = probe.immutable();
        }
        return best;
    }

    static void sighted(ActionContext context, BlockPos pos) {
        context.kingdom().portals().sighted(dimension(context.level()), pos.getX(), pos.getY(), pos.getZ(), day(context.level()))
            .kind = kind(context.level(), pos);
    }

    /** First inventory stack of the item, or EMPTY; the stack itself, so shrinking it spends the real item. */
    static net.minecraft.world.item.ItemStack carried(net.minecraft.world.entity.npc.villager.Villager actor, net.minecraft.world.item.Item item) {
        var inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (inventory.getItem(slot).is(item)) return inventory.getItem(slot);
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    /** Block id of a portal block, kept on the remembered portal so the King can tell nether, end and modded portals apart. */
    static String kind(ServerLevel level, BlockPos pos) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
    }

    /** Forgets a remembered portal at a loaded spot only when no portal block stands anywhere near it. */
    static void forget(ActionContext context, BlockPos pos) {
        if (!GatheringSupport.loaded(context.level(), pos)
            || nearest(context.level(), pos, PortalMemory.SAME_PORTAL_DISTANCE) != null) return;
        context.kingdom().portals().forget(dimension(context.level()), pos.getX(), pos.getY(), pos.getZ());
    }
}
