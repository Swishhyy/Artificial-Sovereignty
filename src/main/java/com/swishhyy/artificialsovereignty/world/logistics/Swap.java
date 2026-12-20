package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;

/** An all-or-nothing exchange between two real inventories; either side may give nothing (null item). */
final class Swap {
    private Swap() {}

    /** Why the exchange cannot happen, or null when it can. */
    static String problem(Container first, Item firstGives, int firstCount, Container second, Item secondGives, int secondCount) {
        if (firstGives != null && PhysicalInventory.count(first, firstGives) < firstCount) return "the carrier lacks " + firstCount + " " + StorageAccess.key(firstGives);
        if (secondGives != null && PhysicalInventory.count(second, secondGives) < secondCount) return "the King lacks " + secondCount + " " + StorageAccess.key(secondGives);
        if (firstGives != null && PhysicalInventory.capacity(second, firstGives) < firstCount) return "the King has no room for " + StorageAccess.key(firstGives);
        if (secondGives != null && PhysicalInventory.capacity(first, secondGives) < secondCount) return "the carrier has no room for " + StorageAccess.key(secondGives);
        return null;
    }

    /** Moves both sides or, if the second move fails, returns the first and reports false. */
    static boolean exchange(Container first, Item firstGives, int firstCount, Container second, Item secondGives, int secondCount) {
        if (problem(first, firstGives, firstCount, second, secondGives, secondCount) != null) return false;
        if (firstGives != null && !PhysicalInventory.transfer(first, second, firstGives, firstCount)) return false;
        if (secondGives == null || PhysicalInventory.transfer(second, first, secondGives, secondCount)) return true;
        if (firstGives != null) PhysicalInventory.transfer(second, first, firstGives, firstCount);
        return false;
    }
}
