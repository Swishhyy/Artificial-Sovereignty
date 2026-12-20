package com.swishhyy.artificialsovereignty.management;

import java.util.HashMap;
import java.util.Map;

/**
 * Which worker is mining, harvesting, felling or using the block at a position, so templates that send
 * several workers to the same remembered block do not collide. Leases expire, so a lost worker frees it.
 */
public final class TargetClaims {
    public static final long LEASE_TICKS = 1200;

    private record Lease(String holder, long expires) {}

    private final Map<Long, Lease> leases = new HashMap<>();

    /** Claims or renews the position for the holder; returns the other holder when someone else has it, else null. */
    public String claim(String holder, long position, long tick) {
        leases.values().removeIf(lease -> lease.expires() <= tick);
        Lease lease = leases.get(position);
        if (lease != null && !lease.holder().equals(holder)) return lease.holder();
        leases.put(position, new Lease(holder, tick + LEASE_TICKS));
        return null;
    }

    public void release(String holder) {
        leases.values().removeIf(lease -> lease.holder().equals(holder));
    }
}
