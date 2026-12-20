package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.farming.FarmingSettings;
import com.swishhyy.artificialsovereignty.farming.UpkeepPlan;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.Map;
import java.util.TreeMap;

/** Pays daily upkeep from a real inventory with bread and the foods farming.json accepts. */
public final class FoodUpkeep {
    private FoodUpkeep() {}

    /** Takes food worth {@code breadUnits} from the inventory, or nothing and false when it cannot. */
    public static boolean pay(Container inventory, int breadUnits) {
        FarmingSettings settings = FarmingSettings.active();
        Map<String, Integer> plan = UpkeepPlan.choose(acceptedFood(inventory, settings), breadUnits, settings.upkeepFoods());
        if (plan == null) return false;
        plan.forEach((id, count) -> PhysicalInventory.take(inventory, BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(id)), count));
        return true;
    }

    /** Counts of carried bread and listed upkeep foods by full item ID (ordinary stacks only, as payment uses). */
    public static Map<String, Integer> acceptedFood(Container inventory, FarmingSettings settings) {
        Map<String, Integer> carried = new TreeMap<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            Item item = stack.getItem();
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            if (settings.breadValue(id) > 0) carried.putIfAbsent(id, PhysicalInventory.count(inventory, item));
        }
        return carried;
    }
}
