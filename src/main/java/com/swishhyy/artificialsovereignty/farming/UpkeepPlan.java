package com.swishhyy.artificialsovereignty.farming;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Chooses which carried food pays a daily upkeep of bread units. Bread is worth one unit and is used
 * first; foods the administrator listed in farming.json follow, cheapest first. All or nothing: when
 * the carried food cannot cover the need, nothing is taken. Minecraft-free.
 */
public final class UpkeepPlan {
    public static final String BREAD = "minecraft:bread";

    private UpkeepPlan() {}

    /**
     * Items (full IDs) and counts to take, or null when {@code carried} cannot cover {@code need}.
     * The last item taken may overpay when its value exceeds what was still owed.
     */
    public static Map<String, Integer> choose(Map<String, Integer> carried, int need, Map<String, Integer> values) {
        Map<String, Integer> take = new LinkedHashMap<>();
        if (need <= 0) return take;
        int owed = need;
        int bread = Math.min(carried.getOrDefault(BREAD, 0), owed);
        if (bread > 0) take.put(BREAD, bread);
        owed -= bread;
        var others = values.entrySet().stream().filter(entry -> !entry.getKey().equals(BREAD) && entry.getValue() > 0)
            .sorted(Comparator.comparingInt((Map.Entry<String, Integer> entry) -> entry.getValue()).thenComparing(Map.Entry::getKey)).toList();
        for (var food : others) {
            if (owed <= 0) break;
            int available = carried.getOrDefault(food.getKey(), 0);
            int count = Math.min(available, (owed + food.getValue() - 1) / food.getValue());
            if (count <= 0) continue;
            take.put(food.getKey(), count);
            owed -= count * food.getValue();
        }
        return owed > 0 ? null : take;
    }

    /** Bread units the carried foods are worth under {@code values} (bread counts one each). */
    public static int worth(Map<String, Integer> carried, Map<String, Integer> values) {
        int total = carried.getOrDefault(BREAD, 0);
        for (var entry : carried.entrySet())
            if (!entry.getKey().equals(BREAD)) total += entry.getValue() * values.getOrDefault(entry.getKey(), 0);
        return total;
    }
}
