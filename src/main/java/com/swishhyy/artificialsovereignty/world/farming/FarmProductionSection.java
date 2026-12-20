package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.economy.PopulationEconomy;
import com.swishhyy.artificialsovereignty.farming.FarmingSettings;
import com.swishhyy.artificialsovereignty.farming.FoodForecast;
import com.swishhyy.artificialsovereignty.farming.ProductionLedger;
import com.swishhyy.artificialsovereignty.farming.UpkeepPlan;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The King's "farm production" observation: seed stock carried by the King and loaded citizens, food
 * in registered storage as last counted, measured output and upkeep, and when known food runs short.
 */
public final class FarmProductionSection {
    public static final int MAX_CHARACTERS = 1200;
    private static final Set<Item> SEEDS = Set.of(Items.WHEAT_SEEDS, Items.BEETROOT_SEEDS, Items.MELON_SEEDS, Items.PUMPKIN_SEEDS,
        Items.TORCHFLOWER_SEEDS, Items.PITCHER_POD, Items.CARROT, Items.POTATO, Items.COCOA_BEANS, Items.NETHER_WART, Items.SWEET_BERRIES);

    private FarmProductionSection() {}

    public static String render(ObservationContext context) {
        long today = context.day();
        FarmingSettings settings = FarmingSettings.active();
        Map<String, Integer> seeds = new TreeMap<>();
        Map<String, Integer> accepted = new TreeMap<>();
        List<Villager> carriers = new ArrayList<>();
        if (context.king() != null) carriers.add(context.king());
        for (CitizenState worker : context.kingdom().workers) {
            Villager villager = FoodSection.loadedVillager(context.server(), worker.uuid);
            if (villager != null && villager.isAlive()) carriers.add(villager);
        }
        for (Villager carrier : carriers) {
            tallySeeds(carrier.getInventory(), seeds);
            FoodUpkeep.acceptedFood(carrier.getInventory(), settings).forEach((item, count) -> accepted.merge(item, count, Integer::sum));
        }
        Map<String, Integer> stored = new TreeMap<>();
        long[] oldest = {Long.MAX_VALUE};
        context.kingdom().construction().storage().sites.values().stream().filter(site -> !site.destroyed && site.observedDay >= 0).forEach(site -> {
            oldest[0] = Math.min(oldest[0], site.observedDay);
            site.counts.forEach((item, count) -> {
                if (isFood(item)) stored.merge(item, count, Integer::sum);
            });
        });
        stored.forEach((item, count) -> {
            String id = Identifier.parse(item).toString();
            if (settings.breadValue(id) > 0) accepted.merge(id, count, Integer::sum);
        });
        ProductionLedger ledger = context.kingdom().farming().ledger();
        int days = ledger.finishedDays(today);
        double need = days > 0 ? ledger.averageConsumption(today)
            : PopulationEconomy.dailyBreadRequired(context.kingdom().workers.size() + 1, context.config().rules().dailyUpkeepBread());
        StringBuilder text = new StringBuilder("seeds carried [").append(list(seeds)).append(']');
        text.append("; food in registered storage").append(oldest[0] == Long.MAX_VALUE ? " (none counted yet; use inventory_storage)"
            : " as counted since day " + oldest[0] + " [" + list(stored) + "]");
        text.append("; output ").append(ledger.render(today));
        text.append("; ").append(FoodForecast.describe(UpkeepPlan.worth(accepted, settings.upkeepFoods()), need,
            FoodForecast.dailyOutput(ledger.totals(today), days, settings), today));
        if (!settings.upkeepFoods().isEmpty()) text.append("; upkeep also accepts ").append(settings.upkeepFoods().entrySet().stream()
            .map(entry -> entry.getKey().replace("minecraft:", "") + "=" + entry.getValue()).collect(Collectors.joining(", "))).append(" bread units each");
        return text.toString();
    }

    private static void tallySeeds(Container inventory, Map<String, Integer> seeds) {
        for (Item seed : SEEDS) {
            int count = PhysicalInventory.count(inventory, seed);
            if (count > 0) seeds.merge(BuiltInRegistries.ITEM.getKey(seed).getPath(), count, Integer::sum);
        }
    }

    private static boolean isFood(String item) {
        Identifier id = Identifier.tryParse(item);
        return id != null && BuiltInRegistries.ITEM.getOptional(id).map(found -> new ItemStack(found).has(DataComponents.FOOD)).orElse(false);
    }

    private static String list(Map<String, Integer> items) {
        return items.entrySet().stream().map(entry -> entry.getKey() + " x" + entry.getValue()).collect(Collectors.joining(", "));
    }
}
