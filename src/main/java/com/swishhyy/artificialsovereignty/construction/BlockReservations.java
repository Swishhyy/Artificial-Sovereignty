package com.swishhyy.artificialsovereignty.construction;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which builder is placing which blueprint position, so two builders never work on the same block.
 * Leases expire, so a builder that died, unloaded or switched jobs never blocks a position for long.
 * Ticks are world game time, which survives restarts, so leases are saved with the project.
 */
public final class BlockReservations {
    public static final long LEASE_TICKS = 1200;

    private record Lease(String holder, long expires) {}

    private final Map<Integer, Lease> leases = new HashMap<>();

    /**
     * Renews the holder's current position if it is still a candidate, otherwise reserves the first
     * candidate nobody else holds. Returns the reserved index, or -1 when every candidate is taken.
     */
    public int reserve(String holder, List<Integer> candidates, long tick) {
        leases.values().removeIf(lease -> lease.expires() <= tick);
        for (var entry : leases.entrySet())
            if (entry.getValue().holder().equals(holder) && candidates.contains(entry.getKey())) {
                entry.setValue(new Lease(holder, tick + LEASE_TICKS));
                return entry.getKey();
            }
        release(holder);
        for (int candidate : candidates)
            if (!leases.containsKey(candidate)) {
                leases.put(candidate, new Lease(holder, tick + LEASE_TICKS));
                return candidate;
            }
        return -1;
    }

    public void release(String holder) {
        leases.values().removeIf(lease -> lease.holder().equals(holder));
    }

    /** Drops leases of holders that are no longer citizens (died, or removed at load); returns how many. */
    public int retainHolders(java.util.Set<String> holders) {
        int before = leases.size();
        leases.values().removeIf(lease -> !holders.contains(lease.holder()));
        return before - leases.size();
    }
}
