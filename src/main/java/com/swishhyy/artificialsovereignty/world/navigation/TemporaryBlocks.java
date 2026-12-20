package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.construction.Sites;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import java.util.function.Predicate;

/**
 * Bridge and scaffold blocks: real full blocks from the citizen's inventory, placed only where the
 * server allows navigation building and the kingdom may edit, never into lava or an entity, and
 * remembered so the citizen can take them down again.
 */
final class TemporaryBlocks {
    private TemporaryBlocks() {}

    /** A carried block suitable for standing on: a full, non-falling cube without a block entity. */
    static BlockItem buildingItem(String id) {
        BlockItem item = Sites.blockItem(id);
        if (item == null) throw new IllegalArgumentException("item must be a placeable block, e.g. dirt or cobblestone");
        if (!standable(item)) throw new IllegalArgumentException(id + " is not a solid, non-falling full block to stand on");
        return item;
    }

    static boolean standable(BlockItem item) {
        var block = item.getBlock();
        return !(block instanceof FallingBlock) && !(block instanceof EntityBlock)
            && block.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** A carried block to build with, with at least {@code count} of it, or null. */
    static BlockItem carried(Citizen actor, int count) {
        var inventory = actor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (inventory.getItem(slot).getItem() instanceof BlockItem item && standable(item)
                    && PhysicalInventory.count(inventory, item) >= count) return item;
        return null;
    }

    static void requireBuildingAllowed() {
        if (!NavigationSettings.active().allowBuilding())
            throw new IllegalArgumentException("navigation building is disabled on this server (navigation.json)");
    }

    /** Whether a position holds nothing solid that a block could not replace (air, water, grass, snow layers...). */
    static boolean replaceable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.canBeReplaced();
    }

    static boolean sturdyFloor(ServerLevel level, BlockPos floor) {
        return level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP);
    }

    /** Places one block from inventory and remembers it; returns why not, or null on success. */
    static String place(ServerLevel level, Citizen actor, Predicate<BlockPos> mayEdit, NavigationRecord record, BlockItem item, BlockPos pos) {
        String name = BuiltInRegistries.ITEM.getKey(item).getPath();
        if (!NavigationSettings.active().allowBuilding()) return "navigation building is disabled on this server";
        if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || !mayEdit.test(pos)) return "cannot build at " + pos.toShortString() + " (unloaded, outside the claim or protected)";
        if (level.getFluidState(pos).is(FluidTags.LAVA)) return "refusing to build into lava at " + pos.toShortString();
        if (!replaceable(level, pos)) return "position " + pos.toShortString() + " is already solid";
        BlockState state = item.getBlock().defaultBlockState();
        if (!level.isUnobstructed(state, pos, CollisionContext.empty())) return "something stands at " + pos.toShortString();
        if (PhysicalInventory.count(actor.getInventory(), item) < 1) return "out of " + name;
        if (!level.setBlock(pos, state, 3)) return "could not place " + name + " at " + pos.toShortString();
        PhysicalInventory.take(actor.getInventory(), item, 1);
        record.rememberTemporary(Terrain.dimension(level), pos, BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        return null;
    }
}
