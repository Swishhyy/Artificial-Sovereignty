package com.swishhyy.artificialsovereignty.military;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Hostile citizens holding positions inside a foreign claim, as reported by the besiegers themselves.
 * Times are overworld game ticks so they survive restarts. A siege lapses when nobody refreshed it.
 */
public final class Siege {
    /** A besieger not seen for this long no longer counts; with none left the siege has lapsed. */
    public static final long LAPSE_TICKS = 2400;
    public static final int MAX_BESIEGERS = 32;

    public long startTick;
    /** Besieger UUID to the last tick it held its position. */
    public Map<String, Long> besiegers = new LinkedHashMap<>();
    /** Tick the target's seat was first held with no defender in sight, or -1. */
    public long occupiedSince = -1;

    public static Siege begin(long now) {
        Siege siege = new Siege();
        siege.startTick = now;
        return siege;
    }

    public void hold(String besieger, long now) {
        besiegers.entrySet().removeIf(entry -> now - entry.getValue() > LAPSE_TICKS);
        if (besiegers.size() < MAX_BESIEGERS || besiegers.containsKey(besieger)) besiegers.put(besieger, now);
    }

    public int active(long now) {
        return (int) besiegers.values().stream().filter(seen -> now - seen <= LAPSE_TICKS).count();
    }

    public boolean lapsed(long now) {
        return active(now) == 0;
    }

    public void occupy(boolean seatHeld, long now) {
        if (!seatHeld) occupiedSince = -1;
        else if (occupiedSince < 0) occupiedSince = now;
    }

    public String describe(long now) {
        return active(now) + " besieger(s) since day " + startTick / 24000L
            + (occupiedSince >= 0 ? ", seat occupied since day " + occupiedSince / 24000L : "");
    }
}
