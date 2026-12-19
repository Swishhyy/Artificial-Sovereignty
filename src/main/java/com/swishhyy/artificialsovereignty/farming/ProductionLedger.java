package com.swishhyy.artificialsovereignty.farming;

import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Per-day farm output (items gained by harvesting, milking, fishing and collecting animal products)
 * and upkeep consumption (bread units paid), for the last {@link #HISTORY_DAYS} days. Minecraft-free.
 */
public final class ProductionLedger {
    public static final int HISTORY_DAYS = 7;
    static final int MAX_ITEMS_PER_DAY = 24;
    static final int MAX_RENDERED_ITEMS = 10;

    public TreeMap<Long, Map<String, Integer>> produced = new TreeMap<>();
    public TreeMap<Long, Integer> consumed = new TreeMap<>();

    public void produced(long day, String item, int count) {
        if (count <= 0) return;
        Map<String, Integer> items = produced().computeIfAbsent(day, ignored -> new TreeMap<>());
        if (!items.containsKey(item) && items.size() >= MAX_ITEMS_PER_DAY) return;
        items.merge(item, count, Integer::sum);
        trim(produced(), day);
    }

    public void consumed(long day, int breadUnits) {
        if (breadUnits <= 0) return;
        consumed().merge(day, breadUnits, Integer::sum);
        trim(consumed(), day);
    }

    /** Items produced over the finished days of the window (today is still running), summed. */
    public Map<String, Integer> totals(long today) {
        Map<String, Integer> totals = new TreeMap<>();
        produced().forEach((day, items) -> { if (day < today && day >= today - HISTORY_DAYS) items.forEach((item, count) -> totals.merge(item, count, Integer::sum)); });
        return totals;
    }

    /** Average bread units paid per finished day in the window; 0 with no finished history. */
    public double averageConsumption(long today) {
        int days = finishedDays(today);
        if (days == 0) return 0;
        return consumed().entrySet().stream().filter(entry -> entry.getKey() < today && entry.getKey() >= today - HISTORY_DAYS)
            .mapToInt(Map.Entry::getValue).sum() / (double) days;
    }

    /** Finished days in the window that the ledger has been recording for. */
    public int finishedDays(long today) {
        long first = Math.min(produced().isEmpty() ? today : produced().firstKey(), consumed().isEmpty() ? today : consumed().firstKey());
        return (int) Math.max(0, Math.min(HISTORY_DAYS, today - first));
    }

    /** Today's output so far and per-day averages of the finished days, as one line. */
    public String render(long today) {
        int days = finishedDays(today);
        Map<String, Integer> todayItems = produced().getOrDefault(today, Map.of());
        StringBuilder text = new StringBuilder("today so far [").append(list(todayItems, 1)).append(']');
        if (days == 0) return text.append("; no finished day recorded yet").toString();
        return text.append("; average per day over the last ").append(days).append(" days [").append(list(totals(today), days))
            .append("]; upkeep paid ").append(String.format(java.util.Locale.ROOT, "%.1f", averageConsumption(today)))
            .append(" bread units/day").toString();
    }

    private static String list(Map<String, Integer> items, int days) {
        return items.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(MAX_RENDERED_ITEMS)
            .map(entry -> entry.getKey() + " " + (days == 1 ? String.valueOf(entry.getValue())
                : String.format(java.util.Locale.ROOT, "%.1f", entry.getValue() / (double) days)))
            .collect(Collectors.joining(", "));
    }

    private TreeMap<Long, Map<String, Integer>> produced() {
        if (produced == null) produced = new TreeMap<>();
        return produced;
    }

    private TreeMap<Long, Integer> consumed() {
        if (consumed == null) consumed = new TreeMap<>();
        return consumed;
    }

    private static void trim(Map<Long, ?> byDay, long today) {
        byDay.keySet().removeIf(day -> day < today - HISTORY_DAYS);
    }
}
