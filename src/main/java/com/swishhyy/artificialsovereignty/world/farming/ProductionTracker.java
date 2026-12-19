package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Records farm output in the kingdom's production ledger as the real items a primitive added to the
 * actor's inventory. Harvesting primitives count everything they bring in; collect_items counts only
 * food and animal products (eggs, wool, leather, feathers, rabbit hide), not building materials.
 */
public final class ProductionTracker {
    private static final Set<String> HARVESTING = Set.of("harvest", "harvest_plant", "milk", "fish");
    private static final String COLLECTING = "collect_items";
    private static final Set<Item> ANIMAL_PRODUCTS = Set.of(Items.LEATHER, Items.FEATHER, Items.RABBIT_HIDE);

    /** Inventory counts taken before a tracked primitive ran. */
    public record Snapshot(boolean harvesting, Map<Item, Integer> counts) {}

    private ProductionTracker() {}

    /** A snapshot when {@code action} produces farm output, otherwise null. */
    public static Snapshot before(String action, Villager actor) {
        boolean harvesting = HARVESTING.contains(action);
        if (!harvesting && !COLLECTING.equals(action)) return null;
        return new Snapshot(harvesting, counts(actor.getInventory()));
    }

    /** Adds what the inventory gained since {@code before} to today's production. */
    public static void after(Snapshot before, KingdomState kingdom, Villager actor, long day) {
        if (before == null) return;
        counts(actor.getInventory()).forEach((item, count) -> {
            int gained = count - before.counts().getOrDefault(item, 0);
            if (gained > 0 && (before.harvesting() || farmProduct(item)))
                kingdom.farming().ledger().produced(day, BuiltInRegistries.ITEM.getKey(item).toString(), gained);
        });
    }

    private static boolean farmProduct(Item item) {
        ItemStack stack = new ItemStack(item);
        return stack.has(DataComponents.FOOD) || stack.is(ItemTags.EGGS) || stack.is(ItemTags.WOOL) || ANIMAL_PRODUCTS.contains(item);
    }

    private static Map<Item, Integer> counts(Container inventory) {
        Map<Item, Integer> counts = new HashMap<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        return counts;
    }
}
