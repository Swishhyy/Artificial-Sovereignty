package com.swishhyy.artificialsovereignty.world.players;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.players.Exchange;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Runs an {@link Exchange} between two real inventories on the server thread: everything moves, or nothing. */
public final class InventoryExchange {
    private InventoryExchange() {}

    /** Resolves a namespaced item ID; unknown IDs are argument errors. */
    public static Item item(String id) {
        Identifier key = Identifier.tryParse(id);
        Item item = key == null ? null : BuiltInRegistries.ITEM.getValue(key);
        if (item == null || item == Items.AIR) throw new IllegalArgumentException("Unknown item " + id);
        return item;
    }

    /** Plain (component-free) items of this ID held in the container. */
    public static int count(Container container, String id) {
        return PhysicalInventory.count(container, item(id));
    }

    /**
     * Takes every item from both sides first, so freed slots can receive, then puts them. Any
     * failure (missing items, no room, or received items landing in an armour, off-hand, body or
     * saddle slot) restores both inventories exactly as they were.
     */
    public static boolean execute(Inventory player, Container king, Exchange exchange) {
        List<ItemStack> playerBefore = snapshot(player), kingBefore = snapshot(king);
        boolean moved = takeAll(player, exchange.fromPlayer()) && takeAll(king, exchange.fromKing())
            && putAll(king, exchange.fromPlayer()) && putAll(player, exchange.fromKing())
            && !gainedOutsideMainSlots(player, playerBefore);
        if (!moved) {
            restore(player, playerBefore);
            restore(king, kingBefore);
        }
        return moved;
    }

    /** Moves exactly these plain items from one container to another, all or nothing. */
    public static boolean move(Container from, Container to, Map<String, Integer> items) {
        List<ItemStack> fromBefore = snapshot(from), toBefore = snapshot(to);
        boolean moved = takeAll(from, items) && putAll(to, items);
        if (!moved) {
            restore(from, fromBefore);
            restore(to, toBefore);
        }
        return moved;
    }

    private static boolean takeAll(Container source, Map<String, Integer> items) {
        for (var entry : items.entrySet())
            if (!PhysicalInventory.take(source, item(entry.getKey()), entry.getValue())) return false;
        return true;
    }

    private static boolean putAll(Container target, Map<String, Integer> items) {
        for (var entry : items.entrySet())
            if (!PhysicalInventory.put(target, item(entry.getKey()), entry.getValue())) return false;
        return true;
    }

    /** Received items belong in the 36 main slots; equipment slots may only lose what was taken from them. */
    private static boolean gainedOutsideMainSlots(Inventory player, List<ItemStack> before) {
        for (int slot = Inventory.INVENTORY_SIZE; slot < before.size(); slot++) {
            ItemStack was = before.get(slot), now = player.getItem(slot);
            if (!now.isEmpty() && !(ItemStack.isSameItemSameComponents(was, now) && now.getCount() <= was.getCount())) return true;
        }
        return false;
    }

    private static List<ItemStack> snapshot(Container container) {
        List<ItemStack> copies = new ArrayList<>(container.getContainerSize());
        for (int slot = 0; slot < container.getContainerSize(); slot++) copies.add(container.getItem(slot).copy());
        return copies;
    }

    private static void restore(Container container, List<ItemStack> copies) {
        for (int slot = 0; slot < copies.size(); slot++) container.setItem(slot, copies.get(slot));
        container.setChanged();
    }
}
