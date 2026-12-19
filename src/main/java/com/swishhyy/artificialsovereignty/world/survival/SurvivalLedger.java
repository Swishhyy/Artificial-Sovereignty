package com.swishhyy.artificialsovereignty.world.survival;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Harm and deaths among the kingdom's members over the last few days, counted by cause, so the King can
 * see what is costing it people. Saved with the kingdom. Minecraft-free so it is unit-testable.
 */
public final class SurvivalLedger {
    public static final int WINDOW_DAYS = 3;
    public static final int MAX_ENTRIES = 48;
    static final int MAX_CAUSE = 40;

    public static final class Entry {
        public long day;
        public String cause;
        public boolean death;
        public boolean king;
        public int count;
    }

    public List<Entry> entries = new ArrayList<>();

    public void hurt(long day, String cause, boolean king) {
        add(day, cause, false, king);
    }

    public void died(long day, String cause, boolean king) {
        add(day, cause, true, king);
    }

    private void add(long day, String cause, boolean death, boolean king) {
        if (entries == null) entries = new ArrayList<>();
        String name = clean(cause);
        entries.removeIf(old -> old.day < day - WINDOW_DAYS);
        for (Entry entry : entries)
            if (entry.day == day && entry.death == death && entry.king == king && entry.cause.equals(name)) {
                entry.count++;
                return;
            }
        Entry entry = new Entry();
        entry.day = day;
        entry.cause = name;
        entry.death = death;
        entry.king = king;
        entry.count = 1;
        entries.add(entry);
        while (entries.size() > MAX_ENTRIES) entries.removeFirst();
    }

    /** Cause names come from damage types and entity ids; keep them short and single-line. */
    static String clean(String cause) {
        String text = cause == null || cause.isBlank() ? "unknown" : cause.replaceAll("[^A-Za-z0-9_:.-]", "_");
        return text.length() > MAX_CAUSE ? text.substring(0, MAX_CAUSE) : text;
    }

    /** "harm ... ; deaths ..." for the last {@link #WINDOW_DAYS} days, or null when nobody was hurt. */
    public String render(long day) {
        if (entries == null || entries.isEmpty()) return null;
        Map<String, Integer> harm = new TreeMap<>(), deaths = new TreeMap<>();
        int kingHarm = 0;
        for (Entry entry : entries) {
            if (entry.day < day - WINDOW_DAYS) continue;
            String key = entry.king ? "you by " + entry.cause : entry.cause;
            (entry.death ? deaths : harm).merge(key, entry.count, Integer::sum);
            if (entry.king && !entry.death) kingHarm += entry.count;
        }
        if (harm.isEmpty() && deaths.isEmpty()) return null;
        StringBuilder text = new StringBuilder("last " + WINDOW_DAYS + " days");
        if (!harm.isEmpty()) text.append("; hurt by ").append(join(harm));
        if (!deaths.isEmpty()) text.append("; DEATHS by ").append(join(deaths))
            .append(" (each death loses a member and the bread spent recruiting it)");
        if (kingHarm > 0) text.append("; your own death ends your reign under the server's death policy");
        return text.toString();
    }

    private static String join(Map<String, Integer> counts) {
        StringBuilder text = new StringBuilder();
        counts.forEach((cause, count) -> text.append(text.isEmpty() ? "" : ", ").append(cause).append(" x").append(count));
        return text.toString();
    }
}
