package com.swishhyy.artificialsovereignty.world.admin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Reads a kingdom's in-memory recent-event history ("category: summary" lines) for the panel journal. */
public final class JournalEntries {
    public static final int MAX_CATEGORIES = 32;
    private static final Pattern CATEGORY = Pattern.compile("[a-zA-Z0-9_-]{1,40}");
    private static final String SEPARATOR = ": ";

    public record Entry(String category, String summary) {}

    private JournalEntries() {}

    /** Entries newest first. A line without a category continues the previous entry's summary. */
    public static List<Entry> parse(String history) {
        List<Entry> oldestFirst = new ArrayList<>();
        if (history == null) return oldestFirst;
        for (String line : history.split("\n")) {
            if (line.isBlank()) continue;
            int separator = line.indexOf(SEPARATOR);
            String category = separator > 0 ? line.substring(0, separator) : "";
            if (CATEGORY.matcher(category).matches()) {
                oldestFirst.add(new Entry(category, line.substring(separator + SEPARATOR.length())));
            } else if (!oldestFirst.isEmpty()) {
                Entry previous = oldestFirst.removeLast();
                oldestFirst.add(new Entry(previous.category(), previous.summary() + " " + line.strip()));
            }
        }
        return oldestFirst.reversed();
    }

    /** Entries whose category equals {@code category} (when given) and whose text contains {@code text}, ignoring case. */
    public static List<Entry> filter(List<Entry> entries, String text, String category) {
        String needle = text.toLowerCase(Locale.ROOT);
        return entries.stream()
            .filter(e -> category.isEmpty() || e.category().equals(category))
            .filter(e -> needle.isEmpty() || (e.category() + SEPARATOR + e.summary()).toLowerCase(Locale.ROOT).contains(needle))
            .toList();
    }

    /** Distinct categories in name order, at most {@link #MAX_CATEGORIES}. */
    public static List<String> categories(List<Entry> entries) {
        var names = new TreeSet<String>();
        for (Entry entry : entries) names.add(entry.category());
        return names.stream().limit(MAX_CATEGORIES).toList();
    }
}
