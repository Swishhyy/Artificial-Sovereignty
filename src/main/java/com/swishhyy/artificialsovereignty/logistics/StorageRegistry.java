package com.swishhyy.artificialsovereignty.logistics;

import com.swishhyy.artificialsovereignty.construction.Materials;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Containers the King registered by name, with the contents last counted there by a citizen.
 * Counts are only as fresh as the last visit; the registry never reads unloaded chunks.
 */
public final class StorageRegistry {
    public static final int MAX_SITES = 24;
    /** Counts older than this many days are flagged stale in the observation. */
    public static final long STALE_DAYS = 2;

    public static final class StorageSite {
        public int x, y, z;
        public String dimension;
        public String category;
        public Map<String, Integer> counts = new TreeMap<>();
        public long observedDay = -1;
        /** A citizen found the loaded position no longer holds a container. */
        public boolean destroyed;

        public int indexed(String item) {
            return counts.getOrDefault(Materials.key(item), 0);
        }
    }

    public Map<String, StorageSite> sites = new LinkedHashMap<>();
    /** Saved since reservations use game time; null in older saves. */
    private ItemReservations reservations;

    public ItemReservations reservations() {
        if (reservations == null) reservations = new ItemReservations();
        return reservations;
    }

    /** Registers or moves a site; the old index is kept only when the position is unchanged. */
    public void register(String name, int x, int y, int z, String dimension, String category) {
        StorageSite old = sites.get(name);
        boolean samePlace = old != null && old.x == x && old.y == y && old.z == z && old.dimension.equals(dimension);
        StorageSite site = samePlace ? old : new StorageSite();
        site.x = x;
        site.y = y;
        site.z = z;
        site.dimension = dimension;
        site.category = category;
        // Registration is only accepted where a container stands, so an old destroyed flag no longer holds.
        site.destroyed = false;
        sites.put(name, site);
    }

    public void forget(String name) {
        sites.remove(name);
    }

    public void record(String name, Map<String, Integer> counts, long day) {
        StorageSite site = sites.get(name);
        if (site == null) return;
        site.counts = new TreeMap<>();
        counts.forEach((item, count) -> site.counts.merge(Materials.key(item), count, Integer::sum));
        site.observedDay = day;
        site.destroyed = false;
    }

    public void markDestroyed(String name, long day) {
        StorageSite site = sites.get(name);
        if (site == null) return;
        site.counts = new TreeMap<>();
        site.observedDay = day;
        site.destroyed = true;
    }

    /** Totals over intact indexed sites, then each site with its age; stale and destroyed sites are flagged. */
    public String summary(long day) {
        if (sites.isEmpty()) return "";
        Map<String, Integer> totals = new TreeMap<>();
        StringBuilder detail = new StringBuilder();
        sites.forEach((name, site) -> {
            detail.append("; ").append(name);
            if (site.category != null) detail.append(" (").append(site.category).append(')');
            detail.append(' ').append(site.x).append(',').append(site.y).append(',').append(site.z).append(": ");
            if (site.destroyed) {
                detail.append("DESTROYED (found day ").append(site.observedDay).append(')');
                return;
            }
            if (site.observedDay < 0) {
                detail.append("never counted");
                return;
            }
            site.counts.forEach((item, count) -> totals.merge(item, count, Integer::sum));
            long age = Math.max(0, day - site.observedDay);
            detail.append(site.counts).append(age == 0 ? " counted today" : " counted " + age + "d ago");
            if (age > STALE_DAYS) detail.append(" STALE");
        });
        return "indexed totals " + totals + detail;
    }
}
