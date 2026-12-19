package com.swishhyy.artificialsovereignty.world.housing;

/** Time-of-day windows in ticks of a 24000-tick day. Minecraft-free. */
public final class DayTime {
    private DayTime() {}

    /** Whether {@code time} lies in [from, to]; a window with from > to wraps past the end of the day. */
    public static boolean within(int time, int from, int to) {
        return from <= to ? time >= from && time <= to : time >= from || time <= to;
    }
}
