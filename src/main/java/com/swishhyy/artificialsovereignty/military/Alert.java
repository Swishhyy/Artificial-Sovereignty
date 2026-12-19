package com.swishhyy.artificialsovereignty.military;

/** A citizen's call for reinforcements: where, how many threats it saw and when (overworld game ticks). */
public record Alert(String by, String squad, int x, int y, int z, String dimension, int threats, long tick) {
    /** Alerts older than this are dropped. */
    public static final long LIFETIME_TICKS = 6000;

    public boolean live(long now) {
        return now - tick <= LIFETIME_TICKS;
    }

    public String describe() {
        return (squad == null ? "" : squad + " ") + by.substring(0, Math.min(8, by.length())) + " needs help at "
            + x + "," + y + "," + z + " (" + threats + " threat(s), day " + tick / 24000L + ")";
    }
}
