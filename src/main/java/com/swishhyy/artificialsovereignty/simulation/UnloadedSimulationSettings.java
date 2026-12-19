package com.swishhyy.artificialsovereignty.simulation;

/**
 * The {@code unloadedSimulation} block of performance.json. Disabled by default: unloaded citizens
 * then only pay upkeep when they load again, exactly as before abstract simulation existed.
 *
 * @param intervalTicks how often unloaded citizens are estimated
 * @param maxCatchUpDays most game days of estimated work a citizen may have pending at once
 * @param productionScale share (0-1] of the measured loaded rate credited while unloaded
 * @param offlineRecruitment whether an unloaded kingdom may queue a recruitment that is confirmed physically on return
 */
public record UnloadedSimulationSettings(Boolean enabled, Integer intervalTicks, Integer maxCatchUpDays,
                                         Double productionScale, Boolean offlineRecruitment) {
    static final int MIN_INTERVAL_TICKS = 200, MAX_INTERVAL_TICKS = 24_000;
    static final int MAX_CATCH_UP_DAYS = 30;
    private static volatile UnloadedSimulationSettings active = defaults();

    public UnloadedSimulationSettings {
        if (enabled == null) enabled = false;
        if (intervalTicks == null) intervalTicks = 1200;
        if (maxCatchUpDays == null) maxCatchUpDays = 3;
        if (productionScale == null) productionScale = 0.5;
        if (offlineRecruitment == null) offlineRecruitment = false;
    }

    public static UnloadedSimulationSettings defaults() {
        return new UnloadedSimulationSettings(null, null, null, null, null);
    }

    /** The settings in force, for decision handlers that have no access to the performance monitor. */
    public static UnloadedSimulationSettings active() {
        return active;
    }

    public static void activate(UnloadedSimulationSettings settings) {
        active = settings;
    }

    public void validate() {
        if (intervalTicks < MIN_INTERVAL_TICKS || intervalTicks > MAX_INTERVAL_TICKS)
            throw new IllegalArgumentException("unloadedSimulation.intervalTicks must be " + MIN_INTERVAL_TICKS + "-" + MAX_INTERVAL_TICKS);
        if (maxCatchUpDays < 1 || maxCatchUpDays > MAX_CATCH_UP_DAYS)
            throw new IllegalArgumentException("unloadedSimulation.maxCatchUpDays must be 1-" + MAX_CATCH_UP_DAYS);
        if (!(productionScale > 0 && productionScale <= 1))
            throw new IllegalArgumentException("unloadedSimulation.productionScale must be above 0 and at most 1");
    }
}
