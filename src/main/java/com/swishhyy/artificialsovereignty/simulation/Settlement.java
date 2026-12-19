package com.swishhyy.artificialsovereignty.simulation;

import java.util.Map;
import java.util.TreeMap;

/**
 * How much of a pending production estimate can be confirmed from what the actor really carries.
 * The share is capped by the scarcest input, outputs are then delivered as far as they fit, and inputs
 * are taken for the largest share actually delivered, so a confirmation never yields more than its
 * real inputs allow and never consumes inputs for goods that were not delivered.
 */
public record Settlement(double fraction, Map<String, Long> deliver) {
    public static Settlement plan(Transaction transaction, Map<String, Integer> carried) {
        double fraction = 1;
        for (var cost : transaction.costs.entrySet())
            fraction = Math.min(fraction, carried.getOrDefault(cost.getKey(), 0) / (double) cost.getValue());
        Map<String, Long> deliver = new TreeMap<>();
        for (var item : transaction.items.entrySet()) {
            long amount = (long) Math.floor(item.getValue() * fraction);
            if (amount > 0) deliver.put(item.getKey(), amount);
        }
        return new Settlement(fraction, deliver);
    }

    public boolean empty() {
        return deliver.isEmpty();
    }

    /** Share of the whole estimate that the delivered amounts represent (the largest per item). */
    public static double deliveredShare(Transaction transaction, Map<String, Long> delivered) {
        double share = 0;
        for (var item : transaction.items.entrySet())
            share = Math.max(share, delivered.getOrDefault(item.getKey(), 0L) / (double) item.getValue());
        return Math.min(1, share);
    }

    /** Inputs to take for a delivered share, rounded up but never beyond what is carried. */
    public static Map<String, Long> inputsFor(Transaction transaction, double share, Map<String, Integer> carried) {
        Map<String, Long> take = new TreeMap<>();
        for (var cost : transaction.costs.entrySet()) {
            long amount = Math.min(carried.getOrDefault(cost.getKey(), 0), (long) Math.ceil(cost.getValue() * share - 1e-9));
            if (amount > 0) take.put(cost.getKey(), amount);
        }
        return take;
    }
}
