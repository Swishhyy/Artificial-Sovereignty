package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The block entity controls recipes, burn times and output. Each operation moves one unit. */
final class FurnaceWork {
    private FurnaceWork() {}

    static Outcome operate(Container inventory, Container furnace, String operation, Item requested) {
        if (furnace.getContainerSize() != 3) return Outcome.FAILURE;
        ItemStack unit = new ItemStack(requested);
        if ("collect".equals(operation)) {
            ItemStack output = furnace.getItem(2);
            if (output.isEmpty()) return Outcome.RUNNING;
            if (!ItemStack.isSameItemSameComponents(output, unit)
                || !PhysicalInventory.put(inventory, requested, 1)) return Outcome.FAILURE;
            furnace.removeItem(2, 1);
        } else {
            int slot = "fuel".equals(operation) ? 1 : "input".equals(operation) ? 0 : -1;
            if (slot < 0 || !furnace.canPlaceItem(slot, unit)) return Outcome.FAILURE;
            ItemStack stack = furnace.getItem(slot);
            if (!stack.isEmpty() && (!ItemStack.isSameItemSameComponents(stack, unit)
                || stack.getCount() >= furnace.getMaxStackSize(unit))) return Outcome.FAILURE;
            if (!PhysicalInventory.take(inventory, requested, 1)) return Outcome.FAILURE;
            if (stack.isEmpty()) furnace.setItem(slot, unit);
            else stack.grow(1);
        }
        furnace.setChanged();
        return Outcome.SUCCESS;
    }
}
