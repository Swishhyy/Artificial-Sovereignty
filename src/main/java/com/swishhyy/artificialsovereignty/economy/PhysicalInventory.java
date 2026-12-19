package com.swishhyy.artificialsovereignty.economy;

import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Server-thread transactions. Check capacity before any debit. */
public final class PhysicalInventory {
    private PhysicalInventory() {}

    private static boolean ordinary(ItemStack stack, Item item) {
        return stack.is(item) && ItemStack.isSameItemSameComponents(stack, new ItemStack(item));
    }

    public static int count(Container source, Item item) {
        int total = 0;
        for (int i = 0; i < source.getContainerSize(); i++) {
            ItemStack stack = source.getItem(i);
            if (ordinary(stack, item)) total += stack.getCount();
        }
        return total;
    }

    public static boolean take(Container source, Item item, int count) {
        if (count < 0 || count(source, item) < count) return false;
        for (int i = 0; i < source.getContainerSize() && count > 0; i++) {
            var stack = source.getItem(i);
            if (!ordinary(stack, item)) continue;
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
            ItemStack candidate = new ItemStack(item);
            if (!target.canPlaceItem(i, candidate)) continue;
            int max = Math.min(candidate.getMaxStackSize(), target.getMaxStackSize(candidate));
            if (stack.isEmpty()) capacity += max;
            else if (ordinary(stack, item)) capacity += Math.max(0, max - stack.getCount());
        }
        return capacity;
    }

    public static boolean put(Container target, Item item, int count) {
        if (count < 0 || capacity(target, item) < count) return false;
        for (int i = 0; i < target.getContainerSize() && count > 0; i++) {
            var stack = target.getItem(i);
            ItemStack candidate = new ItemStack(item);
            if (!target.canPlaceItem(i, candidate)) continue;
            int max = Math.min(candidate.getMaxStackSize(), target.getMaxStackSize(candidate));
            if (stack.isEmpty()) {
                int amount = Math.min(count, max);
                target.setItem(i, new ItemStack(item, amount));
                count -= amount;
            } else if (ordinary(stack, item)) {
                int amount = Math.min(count, Math.max(0, max - stack.getCount()));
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
