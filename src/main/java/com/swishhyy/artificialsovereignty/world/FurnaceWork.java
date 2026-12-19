package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.ContainerStock;
import com.swishhyy.artificialsovereignty.economy.ItemExchange;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The block entity controls recipes, burn times and output. Each operation moves one unit. */
final class FurnaceWork {
    private static final int INPUT_SLOT = 0;
    private static final int FUEL_SLOT = 1;
    private static final int OUTPUT_SLOT = 2;

    private FurnaceWork() {}

    static Outcome operate(Container inventory, Container furnace, String operation, Item requested) {
        if (furnace.getContainerSize() != 3) return Outcome.FAILURE;
        boolean moved;
        if ("collect".equals(operation)) {
            if (furnace.getItem(OUTPUT_SLOT).isEmpty()) return Outcome.RUNNING;
            moved = ItemExchange.move(new FurnaceSlot(furnace, OUTPUT_SLOT, false), new ContainerStock(inventory), requested, 1);
        } else {
            int slot = "fuel".equals(operation) ? FUEL_SLOT : "input".equals(operation) ? INPUT_SLOT : -1;
            if (slot < 0) return Outcome.FAILURE;
            moved = ItemExchange.move(new ContainerStock(inventory), new FurnaceSlot(furnace, slot, true), requested, 1);
        }
        if (!moved) return Outcome.FAILURE;
        furnace.setChanged();
        return Outcome.SUCCESS;
    }

    /** One furnace slot holding plain stacks of a single item; the output slot accepts nothing. */
    private record FurnaceSlot(Container furnace, int slot, boolean insertable) implements ItemExchange.Stock<Item> {
        @Override public int count(Item item) {
            ItemStack stack = furnace.getItem(slot);
            return ItemStack.isSameItemSameComponents(stack, new ItemStack(item)) ? stack.getCount() : 0;
        }

        @Override public int capacity(Item item) {
            ItemStack unit = new ItemStack(item);
            if (!insertable || !furnace.canPlaceItem(slot, unit)) return 0;
            int max = Math.min(unit.getMaxStackSize(), furnace.getMaxStackSize(unit));
            ItemStack stack = furnace.getItem(slot);
            if (stack.isEmpty()) return max;
            return ItemStack.isSameItemSameComponents(stack, unit) ? Math.max(0, max - stack.getCount()) : 0;
        }

        @Override public void take(Item item, int count) {
            furnace.removeItem(slot, count);
        }

        @Override public void put(Item item, int count) {
            ItemStack stack = furnace.getItem(slot);
            if (stack.isEmpty()) furnace.setItem(slot, new ItemStack(item, count));
            else stack.grow(count);
        }
    }
}
