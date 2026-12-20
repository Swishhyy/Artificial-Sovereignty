package com.swishhyy.artificialsovereignty.memory;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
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

/**
 * Permanent one-line-per-day summaries of journal events that have aged out of the detailed journal: counts per
 * category plus the notable and critical events word for word. Built from the events alone, without a model.
 */
public final class DailySummaries {
    static final int MAX_NOTABLE_PER_DAY = 8;
    static final int MAX_NOTABLE_CHARS = 160;
    private static final Gson GSON = new Gson();

    /** One day; a day split across two journal segments has two lines, which readers treat as one day. */
    public record Day(long day, int events, Map<String, Integer> counts, List<String> notable) {
        public String text() {
            StringBuilder text = new StringBuilder(events + " events:");
            counts.forEach((category, count) -> text.append(' ').append(category).append('=').append(count));
            for (String line : notable) text.append("; ").append(line);
            return text.toString();
        }
    }

    private DailySummaries() {}

    public static Path file(Path journal) {
        String name = journal.getFileName().toString();
        return journal.resolveSibling(name.substring(0, name.indexOf('.')) + ".days.jsonl");
    }

    /** Appends the summaries of every day in {@code segment} to {@code days}. Unreadable lines are skipped. */
    static void fold(Path segment, Path days) throws IOException {
        Map<Long, Day> byDay = new TreeMap<>();
        try (BufferedReader reader = Files.newBufferedReader(segment, StandardCharsets.UTF_8)) {
            for (String line; (line = reader.readLine()) != null; ) {
                EventJournal.Event event = parse(line);
                if (event == null || event.day() == null) continue;
                Day day = byDay.computeIfAbsent(event.day(), key -> new Day(key, 0, new TreeMap<>(), new ArrayList<>()));
                day.counts().merge(event.category(), 1, Integer::sum);
                if (EventImportance.of(event.category()) != EventImportance.ROUTINE && day.notable().size() < MAX_NOTABLE_PER_DAY)
                    day.notable().add(KingdomMemory.truncate(event.category() + ": " + event.summary(), MAX_NOTABLE_CHARS));
                byDay.put(event.day(), new Day(day.day(), day.events() + 1, day.counts(), day.notable()));
            }
        }
        if (byDay.isEmpty()) return;
        StringBuilder out = new StringBuilder();
        for (Day day : byDay.values()) out.append(GSON.toJson(day)).append('\n');
        Files.writeString(days, out, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    static List<Day> read(Path days) throws IOException {
        List<Day> result = new ArrayList<>();
        if (!Files.exists(days)) return result;
        try (BufferedReader reader = Files.newBufferedReader(days, StandardCharsets.UTF_8)) {
            for (String line; (line = reader.readLine()) != null; ) {
                try {
                    Day day = GSON.fromJson(line, Day.class);
                    if (day != null && day.counts() != null && day.notable() != null) result.add(day);
                } catch (JsonParseException skipped) {
                    // A torn last line after a crash; the rest of the file is still good.
                }
            }
        }
        return result;
    }

    static EventJournal.Event parse(String line) {
        if (line.isBlank()) return null;
        try {
            EventJournal.Event event = GSON.fromJson(line, EventJournal.Event.class);
            return event == null || event.category() == null || event.summary() == null ? null : event;
        } catch (JsonParseException malformed) {
            return null;
        }
    }
}
