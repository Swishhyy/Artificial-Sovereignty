package com.swishhyy.artificialsovereignty.performance;

import com.google.gson.JsonElement;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Measured size of each persistent subsystem (templates, event memory, geography, construction and so on),
 * summed over all kingdoms as the characters of its saved JSON. A proxy for heap share, not an exact count.
 */
public final class MemoryCensus {
    static final int LISTED = 8;
    private static final double CHARS_PER_KIB = 1024.0;

    private MemoryCensus() {}

    public static Map<String, Long> sizes(Iterable<JsonElement> kingdoms) {
        Map<String, Long> sizes = new HashMap<>();
        for (JsonElement kingdom : kingdoms) {
            if (!kingdom.isJsonObject()) continue;
            for (var field : kingdom.getAsJsonObject().entrySet())
                sizes.merge(field.getKey(), (long) field.getValue().toString().length(), Long::sum);
        }
        return sizes;
    }

    /** The largest subsystems first, plus runtime-only queues. */
    public static String render(Map<String, Long> sizes, int queuedJournalEvents, int lastStateFileCharacters, int scheduledCitizens) {
        long total = sizes.values().stream().mapToLong(Long::longValue).sum();
        String largest = sizes.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
                .thenComparing(Map.Entry.comparingByKey()))
            .limit(LISTED).map(entry -> String.format(Locale.ROOT, "%s %.1f KiB", entry.getKey(), entry.getValue() / CHARS_PER_KIB))
            .collect(Collectors.joining(", "));
        return String.format(Locale.ROOT, "saved state %.1f KiB at the last save (file %.1f KiB)%s; journal events queued %d; scheduler slots %d",
            total / CHARS_PER_KIB, lastStateFileCharacters / CHARS_PER_KIB, largest.isEmpty() ? "" : ", largest: " + largest,
            queuedJournalEvents, scheduledCitizens);
    }
}
