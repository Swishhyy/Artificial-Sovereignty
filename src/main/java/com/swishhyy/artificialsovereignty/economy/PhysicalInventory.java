package com.swishhyy.artificialsovereignty.economy;

import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Server-thread transactions. Check capacity before any debit. */
public final class PhysicalInventory {
    private PhysicalInventory() {}

    public static int count(Container source, Item item) {
        int total = 0;
        for (int i = 0; i < source.getContainerSize(); i++) {
            ItemStack stack = source.getItem(i);
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    public static boolean take(Container source, Item item, int count) {
        if (count < 0 || count(source, item) < count) return false;
        for (int i = 0; i < source.getContainerSize() && count > 0; i++) {
            var stack = source.getItem(i);
            if (!stack.is(item)) continue;
            int removed = Math.min(stack.getCount(), count);
            stack.shrink(removed);
            count -= removed;
        }
        source.setChanged();
        return true;
    }

    public static int capacity(Container target, Item item) {
        int capacity = 0;
        for (int i = 0; i < target.getContainerSize(); i++) {
            var stack = target.getItem(i);
            if (stack.isEmpty()) capacity += new ItemStack(item).getMaxStackSize();
            else if (stack.is(item)) capacity += stack.getMaxStackSize() - stack.getCount();
        }
        return capacity;
    }

    public static boolean put(Container target, Item item, int count) {
        if (count < 0 || capacity(target, item) < count) return false;
        for (int i = 0; i < target.getContainerSize() && count > 0; i++) {
            var stack = target.getItem(i);
            if (stack.isEmpty()) {
                int amount = Math.min(count, new ItemStack(item).getMaxStackSize());
                target.setItem(i, new ItemStack(item, amount));
                count -= amount;
            } else if (stack.is(item)) {
                int amount = Math.min(count, stack.getMaxStackSize() - stack.getCount());
                stack.grow(amount);
                count -= amount;
            }
        }
        target.setChanged();
        return true;
    }

    public static boolean transfer(Container source, Container target, Item item, int count) {
        if (source == target || count <= 0 || capacity(target, item) < count || !take(source, item, count)) return false;
        return put(target, item, count);
    }
}
