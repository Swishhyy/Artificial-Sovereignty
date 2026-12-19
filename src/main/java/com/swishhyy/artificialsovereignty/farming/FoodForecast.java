package com.swishhyy.artificialsovereignty.farming;

import java.util.Locale;
import java.util.Map;

/**
 * Projects when known food runs out from measured upkeep and measured food output, in bread units.
 * Wheat counts a third of a bread (three wheat bake one); foods listed for upkeep count their value;
 * other output is not converted. Minecraft-free.
 */
public final class FoodForecast {
    static final int WHEAT_PER_BREAD = 3;
    static final String WHEAT = "minecraft:wheat";

    private FoodForecast() {}

    /** Bread units per day that the produced items could pay, averaged over {@code days}. */
    public static double dailyOutput(Map<String, Integer> produced, int days, FarmingSettings settings) {
        if (days <= 0) return 0;
        double units = 0;
        for (var entry : produced.entrySet()) {
            String item = entry.getKey();
            units += item.equals(WHEAT) ? entry.getValue() / (double) WHEAT_PER_BREAD : entry.getValue() * settings.breadValue(item);
        }
        return units / days;
    }

    /** One line: net daily change and the day known food runs out at that rate, or that it is not shrinking. */
    public static String describe(int reserveUnits, double dailyNeed, double dailyOutput, long today) {
        double net = dailyOutput - dailyNeed;
        String rate = String.format(Locale.ROOT, "measured output %.1f vs upkeep %.1f bread units/day", dailyOutput, dailyNeed);
        if (dailyNeed <= 0) return rate + "; no upkeep measured yet";
        if (net >= 0) return rate + "; known food is not shrinking at this rate";
        long days = (long) Math.floor(reserveUnits / -net);
        return rate + "; known food (" + reserveUnits + " units) runs short in about " + days + " days (around day " + (today + days) + ")";
    }
}
