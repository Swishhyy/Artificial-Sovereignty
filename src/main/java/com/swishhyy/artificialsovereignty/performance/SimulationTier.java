package com.swishhyy.artificialsovereignty.performance;

/** How often a citizen is stepped. Unloaded citizens are only re-checked, never simulated abstractly. */
public enum SimulationTier {
    NEAR, FAR, UNLOADED;

    /** @param nearestPlayerDistanceSq squared distance to the nearest player in the same dimension, or +infinity if none */
    public static SimulationTier classify(boolean loaded, double nearestPlayerDistanceSq, int nearDistance) {
        if (!loaded) return UNLOADED;
        return nearestPlayerDistanceSq <= (double) nearDistance * nearDistance ? NEAR : FAR;
    }

    public int baseInterval(PerformanceSettings settings) {
        return switch (this) {
            case NEAR -> settings.nearIntervalTicks();
            case FAR -> settings.farIntervalTicks();
            case UNLOADED -> settings.unloadedRecheckTicks();
        };
    }
}
