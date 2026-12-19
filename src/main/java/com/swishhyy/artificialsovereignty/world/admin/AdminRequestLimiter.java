package com.swishhyy.artificialsovereignty.world.admin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** At most one panel page request per player per {@link #MIN_INTERVAL_TICKS}; extra requests are dropped. */
public final class AdminRequestLimiter {
    public static final int MIN_INTERVAL_TICKS = 10;
    private final Map<UUID, Long> lastAllowed = new HashMap<>();

    public boolean allow(UUID player, long tick) {
        Long last = lastAllowed.get(player);
        if (last != null && tick - last < MIN_INTERVAL_TICKS && tick >= last) return false;
        lastAllowed.put(player, tick);
        return true;
    }

    public void forget(UUID player) { lastAllowed.remove(player); }

    public void clear() { lastAllowed.clear(); }
}
