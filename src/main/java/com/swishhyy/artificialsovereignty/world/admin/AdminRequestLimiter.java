package com.swishhyy.artificialsovereignty.world.admin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * At most one panel page request per player per {@link #MIN_INTERVAL_MILLIS}; extra requests are
 * dropped. Measured in wall-clock time, as the client paces itself, because server ticks slow down
 * under load while client ticks do not. The client re-sends a request that gets no answer.
 */
public final class AdminRequestLimiter {
    public static final long MIN_INTERVAL_MILLIS = 500;
    private static final long NANOS_PER_MILLI = 1_000_000L;
    private final Map<UUID, Long> lastAllowed = new HashMap<>();

    public boolean allow(UUID player) {
        return allow(player, System.nanoTime() / NANOS_PER_MILLI);
    }

    /** {@code nowMillis} comes from a monotonic clock. */
    public boolean allow(UUID player, long nowMillis) {
        Long last = lastAllowed.get(player);
        if (last != null && nowMillis - last < MIN_INTERVAL_MILLIS && nowMillis >= last) return false;
        lastAllowed.put(player, nowMillis);
        return true;
    }

    public void forget(UUID player) { lastAllowed.remove(player); }

    public void clear() { lastAllowed.clear(); }
}
