package com.swishhyy.artificialsovereignty.performance;

/**
 * How a citizen is simulated. Tiers 0-1 step loaded citizens; tier 2 citizens are unloaded and only
 * re-checked (upkeep is reconciled when they load); tier 3 citizens are unloaded and, with
 * {@code unloadedSimulation} enabled, accrue estimated production that is confirmed physically on return.
 */
public enum SimulationTier {
    NEAR, FAR, UNLOADED, ABSTRACT;

    /** @param nearestPlayerDistanceSq squared distance to the nearest player in the same dimension, or +infinity if none */
    public static SimulationTier classify(boolean loaded, double nearestPlayerDistanceSq, int nearDistance) {
        if (!loaded) return UNLOADED;
        return nearestPlayerDistanceSq <= (double) nearDistance * nearDistance ? NEAR : FAR;
    }

    public boolean loaded() {
        return this == NEAR || this == FAR;
    }

    public int baseInterval(PerformanceSettings settings) {
        return switch (this) {
            case NEAR -> settings.nearIntervalTicks();
            case FAR -> settings.farIntervalTicks();
            case UNLOADED, ABSTRACT -> settings.unloadedRecheckTicks();
        };
    }
}
