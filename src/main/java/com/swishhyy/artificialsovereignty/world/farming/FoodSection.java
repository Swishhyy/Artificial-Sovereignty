package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The King's "food" observation: bread and other food actually carried by the King and loaded
 * citizens, against daily bread upkeep. Unloaded citizens are reported as unknown, never as empty.
 */
public final class FoodSection {
    private FoodSection() {}

    public static String render(ObservationContext context) {
        int bread = 0;
        int unknown = 0;
        Map<String, Integer> otherFood = new TreeMap<>();
        if (context.king() != null) bread += tally(context.king().getInventory(), otherFood);
        for (CitizenState worker : context.kingdom().workers) {
            Villager villager = loadedVillager(context.server(), worker.uuid);
            if (villager == null || !villager.isAlive()) unknown++;
            else bread += tally(villager.getInventory(), otherFood);
        }
        int population = context.kingdom().workers.size() + 1;
        return FoodRunway.describe(bread, otherFood, population, context.config().rules().dailyUpkeepBread(), unknown);
    }

    /** Adds non-bread food to the map and returns the bread count. */
    private static int tally(Container inventory, Map<String, Integer> otherFood) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || stack.is(Items.BREAD) || !stack.has(DataComponents.FOOD)) continue;
            otherFood.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), stack.getCount(), Integer::sum);
        }
        return PhysicalInventory.count(inventory, Items.BREAD);
    }

    /** The loaded villager with this UUID in any dimension, or null (never evidence of death). */
    public static Villager loadedVillager(MinecraftServer server, String rawUuid) {
        if (rawUuid == null) return null;
        UUID uuid;
        try {
            uuid = UUID.fromString(rawUuid);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(uuid) instanceof Villager villager) return villager;
        }
        return null;
    }
}
