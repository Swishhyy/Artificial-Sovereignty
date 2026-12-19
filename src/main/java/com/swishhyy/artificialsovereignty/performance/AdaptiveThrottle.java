package com.swishhyy.artificialsovereignty.performance;

/**
 * Stretches citizen update intervals while server MSPT is high. Engages as soon as the average
 * crosses a threshold; steps down one level only once the average is well below that level's
 * threshold, so it does not flap around the boundary.
 */
public final class AdaptiveThrottle {
    static final double RECOVERY_FRACTION = 0.85;
    private static final int NORMAL = 0, ELEVATED = 1, SEVERE = 2;
    private int level = NORMAL;

    public void update(double averageMspt, PerformanceSettings settings) {
        int engaged = averageMspt >= settings.severeMspt() ? SEVERE : averageMspt >= settings.elevatedMspt() ? ELEVATED : NORMAL;
        if (engaged > level) level = engaged;
        else while (level > NORMAL && averageMspt < threshold(level, settings) * RECOVERY_FRACTION) level--;
    }

    public int multiplier(PerformanceSettings settings) {
        return switch (level) {
            case SEVERE -> settings.severeSlowdown();
            case ELEVATED -> settings.elevatedSlowdown();
            default -> 1;
        };
    }

    public void reset() { level = NORMAL; }

    private static double threshold(int level, PerformanceSettings settings) {
        return level == SEVERE ? settings.severeMspt() : settings.elevatedMspt();
    }
}
