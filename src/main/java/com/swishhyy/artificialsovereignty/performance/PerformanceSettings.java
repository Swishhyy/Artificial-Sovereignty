package com.swishhyy.artificialsovereignty.performance;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import com.swishhyy.artificialsovereignty.simulation.UnloadedSimulationSettings;
import java.nio.file.Path;

/**
 * Server-owned scheduling budget, simulation tiers, per-tick work budgets, idle sleep, throttling
 * thresholds and unloaded simulation, stored in config/artificial-sovereignty/performance.json.
 * Missing (zero or null) components take defaults.
 *
 * @param pathfindsPerTick path searches citizens may start in one tick before remaining citizens wait
 * @param blockScansPerTick block positions citizens may scan in one tick before remaining citizens wait
 * @param blockPlacementsPerTick block changes citizens may make in one tick before remaining citizens wait
 * @param idleIntervalTicks how long a citizen with no running template sleeps between checks
 */
public record PerformanceSettings(int citizenUpdatesPerTick, int nearDistance, int nearIntervalTicks,
                                  int farIntervalTicks, int unloadedRecheckTicks,
                                  double elevatedMspt, double severeMspt,
                                  int elevatedSlowdown, int severeSlowdown,
                                  int pathfindsPerTick, int blockScansPerTick, int blockPlacementsPerTick,
                                  int idleIntervalTicks, UnloadedSimulationSettings unloadedSimulation) implements SettingsFile.Validated {
    public static final String FILE_NAME = "server/performance.json";
    /** Behavior actions assume one step per 20 game ticks (e.g. wait counts 20 per step). */
    public static final int MINIMUM_INTERVAL_TICKS = 20;
    static final int MAXIMUM_INTERVAL_TICKS = 2400;
    static final int MAXIMUM_UPDATES_PER_TICK = 512;
    static final int MAXIMUM_SLOWDOWN = 16;
    static final int MAXIMUM_PATHFINDS_PER_TICK = 1024;
    static final int MAXIMUM_SCANS_PER_TICK = 10_000_000;
    static final int MAXIMUM_PLACEMENTS_PER_TICK = 65_536;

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
        if (pathfindsPerTick == 0) pathfindsPerTick = 16;
        if (blockScansPerTick == 0) blockScansPerTick = 50_000;
        if (blockPlacementsPerTick == 0) blockPlacementsPerTick = 128;
        if (idleIntervalTicks == 0) idleIntervalTicks = 200;
        if (unloadedSimulation == null) unloadedSimulation = UnloadedSimulationSettings.defaults();
    }

    /** The settings shape before work budgets, idle sleep and unloaded simulation existed; new components take defaults. */
    public PerformanceSettings(int citizenUpdatesPerTick, int nearDistance, int nearIntervalTicks, int farIntervalTicks,
                               int unloadedRecheckTicks, double elevatedMspt, double severeMspt,
                               int elevatedSlowdown, int severeSlowdown) {
        this(citizenUpdatesPerTick, nearDistance, nearIntervalTicks, farIntervalTicks, unloadedRecheckTicks,
            elevatedMspt, severeMspt, elevatedSlowdown, severeSlowdown, 0, 0, 0, 0, null);
    }

    public static PerformanceSettings defaults() {
        return new PerformanceSettings(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, null);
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
        require(pathfindsPerTick >= 1 && pathfindsPerTick <= MAXIMUM_PATHFINDS_PER_TICK, "pathfindsPerTick must be 1-" + MAXIMUM_PATHFINDS_PER_TICK);
        require(blockScansPerTick >= 1000 && blockScansPerTick <= MAXIMUM_SCANS_PER_TICK, "blockScansPerTick must be 1000-" + MAXIMUM_SCANS_PER_TICK);
        require(blockPlacementsPerTick >= 1 && blockPlacementsPerTick <= MAXIMUM_PLACEMENTS_PER_TICK, "blockPlacementsPerTick must be 1-" + MAXIMUM_PLACEMENTS_PER_TICK);
        require(idleIntervalTicks >= MINIMUM_INTERVAL_TICKS && idleIntervalTicks <= MAXIMUM_INTERVAL_TICKS, "idleIntervalTicks must be 20-2400");
        unloadedSimulation.validate();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
