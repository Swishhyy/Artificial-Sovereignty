package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.memory.EventImportance;
import com.swishhyy.artificialsovereignty.memory.MemoryEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * The panel journal: a kingdom's remembered events (its long-term log of notable and critical events
 * plus the rolling recent buffer), newest first, with server-side filters.
 */
public final class JournalEntries {
    public static final int MAX_CATEGORIES = 32;
    private static final String SEPARATOR = ": ";

    /** Filters of one journal request; empty strings and {@link AdminQuery#NO_DAY} disable a filter. */
    public record Filter(String text, String category, String importance, String citizen, int fromDay, int toDay) {
        public static Filter of(AdminQuery query) {
            return new Filter(query.text(), query.category(), query.importance(), query.subject(), query.fromDay(), query.toDay());
        }
    }

    private JournalEntries() {}

    /**
     * Events newest first, each once. A notable event sits in both the long-term log and the recent
     * buffer, so duplicates are merged; events of unknown day sort as oldest.
     */
    public static List<MemoryEvent> of(List<MemoryEvent> remembered) {
        var unique = new LinkedHashMap<String, MemoryEvent>();
        for (MemoryEvent event : remembered) unique.putIfAbsent(event.day() + "|" + event.category() + "|" + event.summary(), event);
        List<MemoryEvent> oldestFirst = new ArrayList<>(unique.values());
        oldestFirst.sort(Comparator.comparingLong(MemoryEvent::day));
        return oldestFirst.reversed();
    }

    public static List<MemoryEvent> filter(List<MemoryEvent> events, Filter filter) {
        String needle = filter.text().toLowerCase(Locale.ROOT);
        String citizen = filter.citizen().toLowerCase(Locale.ROOT);
        return events.stream()
            .filter(e -> filter.category().isEmpty() || e.category().equals(filter.category()))
            .filter(e -> importance(e.importance(), filter.importance()))
            .filter(e -> filter.fromDay() == AdminQuery.NO_DAY || e.day() >= filter.fromDay())
            .filter(e -> filter.toDay() == AdminQuery.NO_DAY || (e.day() != MemoryEvent.UNKNOWN_DAY && e.day() <= filter.toDay()))
            .filter(e -> citizen.isEmpty() || e.summary().toLowerCase(Locale.ROOT).contains(citizen))
            .filter(e -> needle.isEmpty() || (e.category() + SEPARATOR + e.summary()).toLowerCase(Locale.ROOT).contains(needle))
            .toList();
    }

    private static boolean importance(EventImportance actual, String wanted) {
        return switch (wanted) {
            case "" -> true;
            case "important" -> actual != EventImportance.ROUTINE;
            default -> actual.name().equalsIgnoreCase(wanted);
        };
    }

    /** Distinct categories in name order, at most {@link #MAX_CATEGORIES}. */
    public static List<String> categories(List<MemoryEvent> events) {
        var names = new TreeSet<String>();
        for (MemoryEvent event : events) names.add(event.category());
        return names.stream().limit(MAX_CATEGORIES).toList();
    }
}
