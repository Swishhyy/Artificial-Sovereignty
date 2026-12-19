package com.swishhyy.artificialsovereignty.economy;

/**
 * Advisory economics only. World-integrated recruitment must atomically check bed safety,
 * dedicated bed ownership, light, real bread inventory, and max-population limits.
 */
public final class PopulationEconomy {
    private PopulationEconomy() {}

    public static int dailyBreadRequired(int population, int upkeepPerVillager) {
        requireNonnegative(population, upkeepPerVillager);
        return Math.toIntExact((long) population * upkeepPerVillager);
    }

    public static int netDailyBread(int wheatPerDay, int wheatPerBread, int population,
                                    int upkeepPerVillager) {
        requireNonnegative(wheatPerDay, population, upkeepPerVillager);
        if (wheatPerBread < 1) throw new IllegalArgumentException("wheatPerBread must be positive");
        return (wheatPerDay / wheatPerBread) - dailyBreadRequired(population, upkeepPerVillager);
    }

    public static boolean canRecruit(int storedBread, int creationBread, int availableBeds,
                                     int population, int maxPopulation) {
        requireNonnegative(storedBread, creationBread, availableBeds, population, maxPopulation);
        return storedBread >= creationBread && availableBeds > 0 && population < maxPopulation;
    }

    private static void requireNonnegative(int... values) {
        for (int value : values) if (value < 0) throw new IllegalArgumentException("Negative economy input");
    }
}
