package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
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
        return GatheringSupport.loaded(level, pos) && isPortal(level.getBlockState(pos));
    }

    private static boolean isPortal(BlockState state) {
        return state.is(BlockTags.PORTALS) && !state.is(Blocks.END_GATEWAY) || !state.isAir() && DimensionSettings.active().portalBlocks()
            .contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    static boolean isNetherPortal(ServerLevel level, BlockPos pos) {
        return GatheringSupport.loaded(level, pos) && level.getBlockState(pos).is(Blocks.NETHER_PORTAL);
    }

    /**
     * Nearest loaded portal block within the cube radius, or null. Only chunk sections whose palette may hold a portal
     * block are read block by block, so a miss costs a few palette checks instead of a full cube of block reads.
     */
    static BlockPos nearest(ServerLevel level, BlockPos origin, int radius) {
        BlockPos min = origin.offset(-radius, -radius, -radius), max = origin.offset(radius, radius, radius);
        int bottom = Math.max(min.getY(), level.getMinY()), top = Math.min(max.getY(), level.getMaxY());
        BlockPos best = null;
        for (int chunkX = SectionPos.blockToSectionCoord(min.getX()); chunkX <= SectionPos.blockToSectionCoord(max.getX()); chunkX++)
            for (int chunkZ = SectionPos.blockToSectionCoord(min.getZ()); chunkZ <= SectionPos.blockToSectionCoord(max.getZ()); chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) continue;
                for (int sectionY = SectionPos.blockToSectionCoord(bottom); sectionY <= SectionPos.blockToSectionCoord(top); sectionY++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sectionY));
                    if (section.hasOnlyAir() || !section.maybeHas(Portals::isPortal)) continue;
                    for (BlockPos probe : BlockPos.betweenClosed(
                            Math.max(min.getX(), SectionPos.sectionToBlockCoord(chunkX)), Math.max(bottom, SectionPos.sectionToBlockCoord(sectionY)),
                            Math.max(min.getZ(), SectionPos.sectionToBlockCoord(chunkZ)), Math.min(max.getX(), SectionPos.sectionToBlockCoord(chunkX, 15)),
                            Math.min(top, SectionPos.sectionToBlockCoord(sectionY, 15)), Math.min(max.getZ(), SectionPos.sectionToBlockCoord(chunkZ, 15))))
                        if (isPortal(chunk.getBlockState(probe)) && (best == null || probe.distSqr(origin) < best.distSqr(origin))) best = probe.immutable();
                }
            }
        return best;
    }

    static void sighted(ActionContext context, BlockPos pos) {
        context.kingdom().portals().sighted(dimension(context.level()), pos.getX(), pos.getY(), pos.getZ(), day(context.level()))
            .kind = kind(context.level(), pos);
    }

    /** First inventory stack of the item, or EMPTY; the stack itself, so shrinking it spends the real item. */
    static net.minecraft.world.item.ItemStack carried(com.swishhyy.artificialsovereignty.entity.Citizen actor, net.minecraft.world.item.Item item) {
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
