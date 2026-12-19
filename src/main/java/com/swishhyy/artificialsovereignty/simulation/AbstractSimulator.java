package com.swishhyy.artificialsovereignty.simulation;

import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Estimates what an unloaded citizen would have produced from its template's measured loaded rate.
 * The estimate is only a pending transaction; nothing enters an inventory here.
 */
public final class AbstractSimulator {
    public static final long TICKS_PER_DAY = 24_000;
    /** Shortest stretch worth a transaction (one minute of game time). */
    static final long MIN_ESTIMATE_TICKS = 1200;

    private AbstractSimulator() {}

    /**
     * The estimate for one citizen's whole unconfirmed stretch starting at {@code fromTick}, at most
     * {@code maxCatchUpDays} long. It is recomputed from the start each time rather than summed, so
     * rounding never loses small rates; the caller keeps one pending estimate per citizen under a stable ID.
     */
    public static Optional<Transaction> estimate(ProductionRate rate, String citizen, String template, long fromTick, long now,
                                                 UnloadedSimulationSettings settings, String id) {
        if (rate == null || !rate.trusted()) return Optional.empty();
        long covered = Math.min(now - fromTick, settings.maxCatchUpDays() * TICKS_PER_DAY);
        if (covered < MIN_ESTIMATE_TICKS) return Optional.empty();
        double factor = covered * settings.productionScale() / rate.measuredTicks;
        Map<String, Long> items = scaled(rate.gained, factor, false);
        if (items.isEmpty()) return Optional.empty();
        Transaction transaction = new Transaction(id, Transaction.Kind.PRODUCTION, citizen, template, rate.revision, fromTick, fromTick + covered);
        transaction.items = items;
        // Inputs round up so a confirmed estimate never uses fewer real inputs than measured.
        transaction.costs = scaled(rate.consumed, factor, true);
        return Optional.of(transaction);
    }

    private static Map<String, Long> scaled(Map<String, Long> totals, double factor, boolean roundUp) {
        Map<String, Long> result = new TreeMap<>();
        for (var entry : totals.entrySet()) {
            double amount = entry.getValue() * factor;
            long rounded = roundUp ? (long) Math.ceil(amount) : (long) Math.floor(amount);
            if (rounded > 0) result.put(entry.getKey(), rounded);
        }
        return result;
    }
}
