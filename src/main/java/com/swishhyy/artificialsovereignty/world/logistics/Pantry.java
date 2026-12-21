package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.farming.FoodUpkeep;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The kingdom's registered chests and barrels as a food store for upkeep and recruitment, so stockpiles are real
 * containers players can raid. Only storages loaded in the same dimension pay; food-category storages pay first and
 * treasuries never do (department budgets govern those). Every withdrawal is re-counted and ledgered, and any change
 * made since the last count is journaled first, so upkeep never hides a theft.
 */
public final class Pantry {
    static final String FOOD_CATEGORY = "food";

    private Pantry() {}

    /** Takes food worth {@code breadUnits} from one storage that holds enough; false and nothing taken otherwise. */
    public static boolean payUpkeep(ServerLevel level, String kingId, KingdomState kingdom, int breadUnits, String who) {
        return withdraw(level, kingId, kingdom, container -> FoodUpkeep.pay(container, breadUnits), "upkeep for " + who);
    }

    /** Takes {@code count} bread from one storage that holds that many; false and nothing taken otherwise. */
    public static boolean takeBread(ServerLevel level, String kingId, KingdomState kingdom, int count, String purpose) {
        return withdraw(level, kingId, kingdom, container -> PhysicalInventory.take(container, Items.BREAD, count), purpose);
    }

    /** Bread in loaded storages of this dimension (as last counted when a storage is unloaded it does not count). */
    public static int bread(ServerLevel level, KingdomState kingdom) {
        int total = 0;
        for (var entry : sources(level, kingdom)) total += PhysicalInventory.count(entry.container(), Items.BREAD);
        return total;
    }

    /** Total bread-equivalent food units in loaded non-treasury storages of this dimension. */
    public static int foodUnits(ServerLevel level, KingdomState kingdom) {
        int total = 0;
        for (var entry : sources(level, kingdom)) {
            Container container = entry.container();
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                var stack = container.getItem(slot);
                if (stack.isEmpty()) continue;
                if (stack.is(Items.BREAD)) total += stack.getCount();
                else {
                    Integer value = com.swishhyy.artificialsovereignty.farming.VanillaFoods.VALUES.get(
                        BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                    if (value != null) total += value * stack.getCount();
                }
            }
        }
        return total;
    }

    private record Source(String name, Container container) {}

    private static List<Source> sources(ServerLevel level, KingdomState kingdom) {
        var sites = kingdom.construction().storage().sites;
        String dimension = level.dimension().identifier().toString();
        List<Source> food = new ArrayList<>(), other = new ArrayList<>();
        for (var entry : sites.entrySet()) {
            StorageRegistry.StorageSite site = entry.getValue();
            if (site.destroyed || !dimension.equals(site.dimension) || StorageRegistry.TREASURY.equals(site.category)) continue;
            Container container = StorageAccess.peek(level, site);
            if (container == null) continue;
            (FOOD_CATEGORY.equals(site.category) ? food : other).add(new Source(entry.getKey(), container));
        }
        food.addAll(other);
        return food;
    }

    private static boolean withdraw(ServerLevel level, String kingId, KingdomState kingdom, Predicate<Container> pay, String purpose) {
        StorageRegistry registry = kingdom.construction().storage();
        long day = level.getServer().overworld().getGameTime() / 24000L;
        for (Source source : sources(level, kingdom)) {
            Map<String, Integer> before = StorageAccess.count(source.container());
            Map<String, Integer> outside = registry.observe(source.name(), before, StorageAccess.freeSlots(source.container()), day);
            if (!outside.isEmpty()) SovereigntyGame.logEvent(level.getServer(), kingId, "storage", "Storage " + source.name()
                + " changed outside logistics: " + StorageRegistry.signed(outside));
            if (!pay.test(source.container())) continue;
            Map<String, Integer> after = StorageAccess.count(source.container());
            for (var item : before.entrySet()) {
                int taken = item.getValue() - after.getOrDefault(item.getKey(), 0);
                if (taken <= 0) continue;
                registry.recordTransfer(source.name(), after, StorageAccess.freeSlots(source.container()), day, item.getKey(), -taken,
                    "Pantry took " + taken + " " + item.getKey() + " from " + source.name() + " for " + purpose);
            }
            return true;
        }
        return false;
    }
}
