package com.swishhyy.artificialsovereignty.performance;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned scheduling budget, simulation tiers and throttling thresholds, stored in
 * config/artificial-sovereignty/performance.json. Missing (zero) components take defaults.
 */
public record PerformanceSettings(int citizenUpdatesPerTick, int nearDistance, int nearIntervalTicks,
                                  int farIntervalTicks, int unloadedRecheckTicks,
                                  double elevatedMspt, double severeMspt,
                                  int elevatedSlowdown, int severeSlowdown) implements SettingsFile.Validated {
    public static final String FILE_NAME = "performance.json";
    /** Behavior actions assume one step per 20 game ticks (e.g. wait counts 20 per step). */
    public static final int MINIMUM_INTERVAL_TICKS = 20;
    static final int MAXIMUM_INTERVAL_TICKS = 2400;
    static final int MAXIMUM_UPDATES_PER_TICK = 512;
    static final int MAXIMUM_SLOWDOWN = 16;

    public PerformanceSettings {
        if (citizenUpdatesPerTick == 0) citizenUpdatesPerTick = 8;
        if (nearDistance == 0) nearDistance = 64;
        if (nearIntervalTicks == 0) nearIntervalTicks = 20;
        if (farIntervalTicks == 0) farIntervalTicks = 60;
        if (unloadedRecheckTicks == 0) unloadedRecheckTicks = 100;
        if (elevatedMspt == 0) elevatedMspt = 40;
        if (severeMspt == 0) severeMspt = 48;
        if (elevatedSlowdown == 0) elevatedSlowdown = 2;
        if (severeSlowdown == 0) severeSlowdown = 4;
    }

    public static PerformanceSettings defaults() {
        return new PerformanceSettings(0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    public static PerformanceSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, PerformanceSettings.class, PerformanceSettings::defaults);
    }

    @Override
    public void validate() {
        require(citizenUpdatesPerTick >= 1 && citizenUpdatesPerTick <= MAXIMUM_UPDATES_PER_TICK, "citizenUpdatesPerTick must be 1-" + MAXIMUM_UPDATES_PER_TICK);
        require(nearDistance >= 8 && nearDistance <= 4096, "nearDistance must be 8-4096 blocks");
        require(nearIntervalTicks >= MINIMUM_INTERVAL_TICKS && nearIntervalTicks <= MAXIMUM_INTERVAL_TICKS, "nearIntervalTicks must be 20-2400");
        require(farIntervalTicks >= nearIntervalTicks && farIntervalTicks <= MAXIMUM_INTERVAL_TICKS, "farIntervalTicks must be nearIntervalTicks-2400");
        require(unloadedRecheckTicks >= MINIMUM_INTERVAL_TICKS && unloadedRecheckTicks <= MAXIMUM_INTERVAL_TICKS, "unloadedRecheckTicks must be 20-2400");
        require(elevatedMspt > 0 && elevatedMspt < severeMspt && severeMspt <= 1000, "need 0 < elevatedMspt < severeMspt <= 1000");
        require(elevatedSlowdown >= 1 && elevatedSlowdown <= severeSlowdown && severeSlowdown <= MAXIMUM_SLOWDOWN, "need 1 <= elevatedSlowdown <= severeSlowdown <= 16");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
