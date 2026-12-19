package com.swishhyy.artificialsovereignty.logistics;

import com.swishhyy.artificialsovereignty.construction.Materials;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
    /** Category whose storages hold government reserves; department budgets limit withdrawals from them. */
    public static final String TREASURY = "treasury";
    /** Daily snapshots of indexed totals kept for production/consumption history. */
    public static final int HISTORY_DAYS = 8;
    /** Recent citizen transfers kept for the logistics section. */
    public static final int MAX_TRANSFERS = 12;
    /** Distinct items kept in one storage's in/out ledger. */
    static final int MAX_LEDGER_ITEMS = 32;

    public static final class StorageSite {
        public int x, y, z;
        public String dimension;
        public String category;
        public Map<String, Integer> counts = new TreeMap<>();
        public long observedDay = -1;
        /** A citizen found the loaded position no longer holds a container. */
        public boolean destroyed;
        /** Empty slots at the last count; -1 until a count recorded them. */
        public int freeSlots = -1;
        /** Items citizens deposited into and withdrew from this storage since it was registered here. */
        public Map<String, Integer> deposited = new TreeMap<>();
        public Map<String, Integer> withdrawn = new TreeMap<>();

        /** Older saves hold null ledgers. */
        public Map<String, Integer> deposited() {
            if (deposited == null) deposited = new TreeMap<>();
            return deposited;
        }

        public Map<String, Integer> withdrawn() {
            if (withdrawn == null) withdrawn = new TreeMap<>();
            return withdrawn;
        }

        public int indexed(String item) {
            return counts.getOrDefault(Materials.key(item), 0);
        }
    }

    public Map<String, StorageSite> sites = new LinkedHashMap<>();
    /** Saved since reservations use game time; null in older saves. */
    private ItemReservations reservations;
    /** Indexed totals at the end of each recent day on which any storage was counted; null in older saves. */
    public TreeMap<Long, Map<String, Integer>> history = new TreeMap<>();
    /** Newest last; null in older saves. */
    public List<String> transfers = new ArrayList<>();
    private transient ItemReservations reservations;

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
        record(name, counts, -1, day);
    }

    public void record(String name, Map<String, Integer> counts, int freeSlots, long day) {
        StorageSite site = sites.get(name);
        if (site == null) return;
        site.counts = new TreeMap<>();
        counts.forEach((item, count) -> site.counts.merge(Materials.key(item), count, Integer::sum));
        site.observedDay = day;
        site.destroyed = false;
        site.freeSlots = freeSlots;
        snapshot(day);
    }

    /**
     * Records a citizen's fresh count and returns how each item changed since the previous count
     * (empty when there was none). Citizens re-count right after their own transfers, so any change
     * found here was made by someone else: players, hoppers or plain transfer_items.
     */
    public Map<String, Integer> observe(String name, Map<String, Integer> counts, int freeSlots, long day) {
        StorageSite site = sites.get(name);
        Map<String, Integer> change = new TreeMap<>();
        if (site != null && site.observedDay >= 0 && !site.destroyed) {
            Map<String, Integer> fresh = new TreeMap<>();
            counts.forEach((item, count) -> fresh.merge(Materials.key(item), count, Integer::sum));
            site.counts.forEach((item, count) -> change.merge(item, -count, Integer::sum));
            fresh.forEach((item, count) -> change.merge(item, count, Integer::sum));
            change.values().removeIf(delta -> delta == 0);
        }
        record(name, counts, freeSlots, day);
        return change;
    }

    /** Records the count after a citizen moved {@code delta} of an item (positive in, negative out) and logs it. */
    public void recordTransfer(String name, Map<String, Integer> counts, int freeSlots, long day, String item, int delta, String line) {
        StorageSite site = sites.get(name);
        if (site == null) return;
        record(name, counts, freeSlots, day);
        String key = Materials.key(item);
        Map<String, Integer> ledger = delta > 0 ? site.deposited() : site.withdrawn();
        if (ledger.containsKey(key) || ledger.size() < MAX_LEDGER_ITEMS) ledger.merge(key, Math.abs(delta), Integer::sum);
        transfers().add("day " + day + " " + line);
        while (transfers.size() > MAX_TRANSFERS) transfers.removeFirst();
    }

    public List<String> transfers() {
        if (transfers == null) transfers = new ArrayList<>();
        return transfers;
    }

    public TreeMap<Long, Map<String, Integer>> history() {
        if (history == null) history = new TreeMap<>();
        return history;
    }

    /** Indexed totals over intact, counted sites. */
    public Map<String, Integer> totals() {
        Map<String, Integer> totals = new TreeMap<>();
        sites.values().forEach(site -> {
            if (!site.destroyed && site.observedDay >= 0) site.counts.forEach((item, count) -> totals.merge(item, count, Integer::sum));
        });
        return totals;
    }

    /** Totals in treasury-category storages: the government's reserves as last counted. */
    public Map<String, Integer> reserves() {
        Map<String, Integer> totals = new TreeMap<>();
        sites.values().forEach(site -> {
            if (TREASURY.equals(site.category) && !site.destroyed && site.observedDay >= 0)
                site.counts.forEach((item, count) -> totals.merge(item, count, Integer::sum));
        });
        return totals;
    }

    private void snapshot(long day) {
        history().put(day, totals());
        while (history.size() > HISTORY_DAYS) history.pollFirstEntry();
    }

    /**
     * Day-over-day change of the indexed totals, newest first, e.g. "day 12: bread +5, wheat -3".
     * Changes mix production, consumption, hauling between counted and uncounted places and re-counts.
     */
    public String historySummary() {
        StringBuilder text = new StringBuilder();
        Map<String, Integer> previous = null;
        List<String> lines = new ArrayList<>();
        for (var entry : history().entrySet()) {
            if (previous != null) {
                Map<String, Integer> change = new TreeMap<>();
                previous.forEach((item, count) -> change.merge(item, -count, Integer::sum));
                entry.getValue().forEach((item, count) -> change.merge(item, count, Integer::sum));
                change.values().removeIf(delta -> delta == 0);
                lines.add("day " + entry.getKey() + ": " + (change.isEmpty() ? "no change" : signed(change)));
            }
            previous = entry.getValue();
        }
        for (int i = lines.size() - 1; i >= 0; i--) text.append(text.isEmpty() ? "" : "; ").append(lines.get(i));
        return text.toString();
    }

    public static String signed(Map<String, Integer> change) {
        StringBuilder text = new StringBuilder();
        change.forEach((item, delta) -> text.append(text.isEmpty() ? "" : ", ").append(item).append(delta > 0 ? " +" : " ").append(delta));
        return text.toString();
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
            if (site.freeSlots >= 0) detail.append(", ").append(site.freeSlots).append(" free slots");
            if (age > STALE_DAYS) detail.append(" STALE");
        });
        return "indexed totals " + totals + detail;
    }
}
