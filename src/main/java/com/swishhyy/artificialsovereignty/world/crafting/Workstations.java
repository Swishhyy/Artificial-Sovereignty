package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import java.util.Map;

/** Shared checks for station primitives: the citizen must stand at the station and carry real inputs. */
final class Workstations {
    /** Same reach as the crafting-table check in the core craft primitive. */
    private static final int HORIZONTAL_REACH = 3;
    private static final int VERTICAL_REACH = 2;

    private Workstations() {}

    static boolean nearby(ActionContext context, Block station) {
        BlockPos center = context.actor().blockPosition();
        var level = context.level();
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-HORIZONTAL_REACH, -VERTICAL_REACH, -HORIZONTAL_REACH),
                center.offset(HORIZONTAL_REACH, VERTICAL_REACH, HORIZONTAL_REACH)))
            if (level.hasChunkAt(probe) && level.getBlockState(probe).is(station)) return true;
        return false;
    }

    /** True when the result is a plain stack, which is all physical inventory accounting moves. */
    static boolean ordinary(ItemStack stack) {
        return !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, new ItemStack(stack.getItem()));
    }

    /** Consumes every input and stores the output atomically, or changes nothing. */
    static boolean exchange(Container inventory, Map<Item, Integer> inputs, ItemStack output) {
        if (PhysicalInventory.capacity(inventory, output.getItem()) < output.getCount()) return false;
        for (var input : inputs.entrySet())
            if (PhysicalInventory.count(inventory, input.getKey()) < input.getValue()) return false;
        for (var input : inputs.entrySet()) PhysicalInventory.take(inventory, input.getKey(), input.getValue());
        return PhysicalInventory.put(inventory, output.getItem(), output.getCount());
    }
}
