package com.swishhyy.artificialsovereignty.simulation;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What one template's actors measurably gained and used up in their real inventories while loaded,
 * per game tick of loaded work. Gains count only during producing primitives and losses during any
 * primitive except plain transfers, so moving goods between chests is never mistaken for production.
 */
public final class ProductionRate {
    /**
     * Primitives whose inventory gains are renewable output (harvests, wool, milk) or conversions of real
     * inputs (smelted, crafted, cut or smithed goods). Mining and felling are excluded: an estimate could
     * not remove the finite blocks it would credit.
     */
    public static final Set<String> PRODUCING = Set.of("harvest", "harvest_plant", "shear", "milk",
        "furnace", "craft", "stonecut", "smith");
    /** Primitives that only move existing goods (including into or out of equipment slots); neither their gains nor their losses are production. */
    public static final Set<String> TRANSFERS = Set.of("transfer_items", "haul", "store", "fetch", "inventory_storage", "collect_items",
        "equip", "unequip", "equip_armor", "unequip_armor", "select_tool");
    static final int MAX_ITEMS = 32;
    static final int MAX_SOURCES = 16;
    /** Loaded work needed before a rate is trusted for extrapolation (two minutes of game time). */
    public static final long MIN_MEASURED_TICKS = 2400;

    public int revision;
    public long measuredTicks;
    public Map<String, Long> gained = new TreeMap<>();
    public Map<String, Long> consumed = new TreeMap<>();
    /** Producing primitives seen, used to decide which infrastructure a confirmation must find. */
    public Set<String> sources = new LinkedHashSet<>();

    public ProductionRate() {}

    public ProductionRate(int revision) {
        this.revision = revision;
    }

    /** Adds one action's real inventory change (positive gains, negative losses). */
    public void record(String action, Map<String, Integer> delta) {
        if (TRANSFERS.contains(action)) return;
        boolean producing = PRODUCING.contains(action);
        for (var entry : delta.entrySet()) {
            int change = entry.getValue();
            if (change > 0 && producing) add(gained, entry.getKey(), change);
            else if (change < 0) add(consumed, entry.getKey(), -change);
        }
        if (producing && delta.values().stream().anyMatch(change -> change > 0) && sources.size() < MAX_SOURCES) sources.add(action);
    }

    public void recordTicks(long ticks) {
        measuredTicks += Math.max(0, ticks);
    }

    public boolean trusted() {
        return measuredTicks >= MIN_MEASURED_TICKS && !gained.isEmpty();
    }

    private static void add(Map<String, Long> totals, String item, long amount) {
        if (totals.containsKey(item) || totals.size() < MAX_ITEMS) totals.merge(item, amount, Long::sum);
    }
}
