package com.swishhyy.artificialsovereignty.economy;

/** Daily bread a population needs, for food forecasts. Real upkeep is paid from physical inventories. */
public final class PopulationEconomy {
    private PopulationEconomy() {}

    public static int dailyBreadRequired(int population, int upkeepPerVillager) {
        requireNonnegative(population, upkeepPerVillager);
        return Math.toIntExact((long) population * upkeepPerVillager);
    }

    private static void requireNonnegative(int... values) {
        for (int value : values) if (value < 0) throw new IllegalArgumentException("Negative economy input");
    }
}
