package com.swishhyy.artificialsovereignty.world.crafting;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import java.util.function.Predicate;

/**
 * Slot-exact moves of carried stacks, including damaged, enchanted, named or potion stacks that the
 * ordinary-item accounting in PhysicalInventory deliberately ignores. Every exchange is all-or-nothing.
 */
public final class CarriedStacks {
    /** Remove {@code count} items from inventory slot {@code slot}. */
    public record Take(int slot, int count) {}

    private CarriedStacks() {}

    /** First slot holding {@code item} that passes {@code filter}; plain stacks are preferred over modified ones. */
    public static int find(SimpleContainer inventory, Item item, Predicate<ItemStack> filter) {
        int modified = -1;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.is(item) || !filter.test(stack)) continue;
            if (Workstations.ordinary(stack)) return slot;
            if (modified < 0) modified = slot;
        }
        return modified;
    }

    public static int find(SimpleContainer inventory, Item item) {
        return find(inventory, item, stack -> true);
    }

    /** Takes covering {@code count} plain {@code item} stacks across slots, or null when the inventory holds fewer. */
    public static List<Take> plain(SimpleContainer inventory, Item item, int count) {
        List<Take> takes = new java.util.ArrayList<>();
        for (int slot = 0; slot < inventory.getContainerSize() && count > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.is(item) || !Workstations.ordinary(stack)) continue;
            int taken = Math.min(count, stack.getCount());
            takes.add(new Take(slot, taken));
            count -= taken;
        }
        return count > 0 ? null : takes;
    }

    /** A detached copy for planning or trial runs; changes to it never reach the real inventory. */
    public static SimpleContainer copy(SimpleContainer inventory) {
        SimpleContainer copy = new SimpleContainer(inventory.getContainerSize());
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) copy.setItem(slot, inventory.getItem(slot).copy());
        return copy;
    }

    /**
     * Applies the removals and then stores every output, or changes nothing when a slot runs short or the
     * outputs do not fit. Works on a copy first so a failed check never leaves a partial transaction.
     */
    public static boolean exchange(SimpleContainer inventory, List<Take> takes, List<ItemStack> outputs) {
        SimpleContainer trial = copy(inventory);
        for (Take take : takes) {
            if (take.count() <= 0 || trial.getItem(take.slot()).getCount() < take.count()) return false;
            trial.removeItem(take.slot(), take.count());
        }
        for (ItemStack output : outputs)
            if (!output.isEmpty() && !trial.addItem(output.copy()).isEmpty()) return false;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) inventory.setItem(slot, trial.getItem(slot));
        inventory.setChanged();
        return true;
    }
}
