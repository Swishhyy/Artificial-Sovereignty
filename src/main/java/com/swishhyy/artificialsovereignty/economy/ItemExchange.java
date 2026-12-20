package com.swishhyy.artificialsovereignty.economy;

import java.util.Map;

/**
 * The only two shapes of physical item transaction the station primitives use. Every check runs before
 * the first debit, so a full inventory, a missing input or a full furnace slot changes nothing; nothing
 * is ever produced without its inputs being consumed, and nothing is consumed without room for the result.
 */
public final class ItemExchange {
    private ItemExchange() {}

    /** Somewhere items are counted and stored; {@code take}/{@code put} are only called after the checks pass. */
    public interface Stock<K> {
        int count(K item);

        int capacity(K item);

        void take(K item, int count);

        void put(K item, int count);
    }

    /**
     * Consumes every input and stores the output in the same stock, or changes nothing. Room for the
     * output is checked before inputs are consumed, so a full inventory refuses even when consuming would free a slot.
     */
    public static <K> boolean exchange(Stock<K> stock, Map<K, Integer> inputs, K output, int outputCount) {
        if (outputCount <= 0 || inputs.isEmpty() || stock.capacity(output) < outputCount) return false;
        for (var input : inputs.entrySet())
            if (input.getValue() <= 0 || stock.count(input.getKey()) < input.getValue()) return false;
        for (var input : inputs.entrySet()) stock.take(input.getKey(), input.getValue());
        stock.put(output, outputCount);
        return true;
    }

    /** Moves {@code count} items between two different stocks, or changes nothing. */
    public static <K> boolean move(Stock<K> from, Stock<K> to, K item, int count) {
        if (from.equals(to) || count <= 0 || from.count(item) < count || to.capacity(item) < count) return false;
        from.take(item, count);
        to.put(item, count);
        return true;
    }
}
