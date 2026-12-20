package com.swishhyy.artificialsovereignty.world.survival;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * When each managed member was last hurt, in server ticks, so a state machine can react to harm
 * (condition hurt_recently) without a strategic request. Server thread only; not saved.
 */
public final class HurtMemory {
    public static final int MAX_SECONDS = 60;
    static final int TICKS_PER_SECOND = 20;
    /** Above this many remembered members, entries older than the longest window are dropped. */
    static final int PRUNE_ABOVE = 1024;

    // shortcut: process-wide, like CitizenMotion's bodies; conditions have no game access.
    private static final Map<UUID, Long> LAST_HURT = new HashMap<>();

    private HurtMemory() {}

    public static void hurt(UUID member, long tick) {
        LAST_HURT.put(member, tick);
        if (LAST_HURT.size() > PRUNE_ABOVE) LAST_HURT.values().removeIf(last -> tick - last > MAX_SECONDS * TICKS_PER_SECOND);
    }

    public static boolean hurtWithin(UUID member, long tick, int seconds) {
        Long last = LAST_HURT.get(member);
        return last != null && tick - last <= (long) seconds * TICKS_PER_SECOND;
    }

    public static void forget(UUID member) {
        LAST_HURT.remove(member);
    }

    public static void clear() {
        LAST_HURT.clear();
    }
}
