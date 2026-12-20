package com.swishhyy.artificialsovereignty.memory;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Permanent one-line-per-day summaries of short-term days that were cleared: counts per category plus the notable
 * and critical events word for word. Built from the events alone, without a model. Stored as
 * {@code long-term/day-summaries.md}, one {@code - Day <n>: <text>} bullet per day.
 */
public final class DailySummaries {
    public static final String FILE = "day-summaries.md";
    static final int MAX_NOTABLE_PER_DAY = 8;
    static final int MAX_NOTABLE_CHARS = 160;
    private static final Pattern LINE = Pattern.compile("^- Day (-?\\d+): (.*)$");

    /** One day's summary text. */
    public record Day(long day, String text) {}

    private DailySummaries() {}

    public static Path file(Path longTerm) {
        return longTerm.resolve(FILE);
    }

    /** The summary of one day's events: counts per category, then notable events word for word. */
    static String summarize(List<EventJournal.Event> events) {
        Map<String, Integer> counts = new TreeMap<>();
        List<String> notable = new ArrayList<>();
        for (EventJournal.Event event : events) {
            counts.merge(event.category(), 1, Integer::sum);
            if (EventImportance.of(event.category()) != EventImportance.ROUTINE && notable.size() < MAX_NOTABLE_PER_DAY)
                notable.add(KingdomMemory.truncate(event.category() + ": " + event.summary(), MAX_NOTABLE_CHARS));
        }
        StringBuilder text = new StringBuilder(events.size() + " events:");
        counts.forEach((category, count) -> text.append(' ').append(category).append('=').append(count));
        for (String line : notable) text.append("; ").append(line);
        return text.toString();
    }

    /** Appends the summary of a cleared day. A day without events adds nothing. */
    static void fold(long day, List<EventJournal.Event> events, Path days) throws IOException {
        if (events.isEmpty()) return;
        Files.createDirectories(days.getParent());
        if (!Files.exists(days)) Files.writeString(days, "# Day summaries\n\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE);
        Files.writeString(days, "- Day " + day + ": " + EventJournal.oneLine(summarize(events)) + "\n",
            StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    /** Appends a summary line as written by an older save, used when converting it. */
    static void appendText(long day, String text, Path days) throws IOException {
        Files.createDirectories(days.getParent());
        if (!Files.exists(days)) Files.writeString(days, "# Day summaries\n\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE);
        Files.writeString(days, "- Day " + day + ": " + EventJournal.oneLine(text) + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    static List<Day> read(Path days) throws IOException {
        List<Day> result = new ArrayList<>();
        if (!Files.exists(days)) return result;
        try (BufferedReader reader = Files.newBufferedReader(days, StandardCharsets.UTF_8)) {
            for (String line; (line = reader.readLine()) != null; ) {
                Matcher matcher = LINE.matcher(line);
                if (matcher.matches()) result.add(new Day(Long.parseLong(matcher.group(1)), matcher.group(2)));
            }
        }
        return result;
    }
}
