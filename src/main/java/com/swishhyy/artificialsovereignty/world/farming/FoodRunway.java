package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.economy.PopulationEconomy;
import java.util.Map;
import java.util.stream.Collectors;

/** Describes the kingdom's known food against bread upkeep, comma-separated within one section. Minecraft-free. */
public final class FoodRunway {
    static final int MAX_LISTED_FOODS = 8;

    private FoodRunway() {}

    /** Whole days the known bread covers, or -1 when upkeep is zero. */
    public static int days(int bread, int dailyNeed) {
        if (bread < 0 || dailyNeed < 0) throw new IllegalArgumentException("Negative food values");
        return dailyNeed == 0 ? -1 : bread / dailyNeed;
    }

    public static String describe(int bread, Map<String, Integer> otherFood, int population,
                                  int upkeepPerPerson, int unknownCitizens) {
        int need = PopulationEconomy.dailyBreadRequired(population, upkeepPerPerson);
        int days = days(bread, need);
        String others = otherFood.entrySet().stream().limit(MAX_LISTED_FOODS)
            .map(entry -> entry.getKey() + " x" + entry.getValue()).collect(Collectors.joining(", "));
        StringBuilder text = new StringBuilder()
            .append("bread ").append(bread)
            .append(", other food [").append(others).append(']')
            .append(", upkeep ").append(need).append(" bread/day for ").append(population).append(" people")
            .append(", runway ").append(days < 0 ? "unlimited (no bread upkeep)" : days + " days if all bread were shared");
        if (unknownCitizens > 0) {
            text.append(", ").append(unknownCitizens)
                .append(" citizens unloaded, their inventories unknown and not counted");
        }
        return text.toString();
    }
}
