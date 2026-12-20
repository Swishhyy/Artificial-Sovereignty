package com.swishhyy.artificialsovereignty.memory;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts the journals older versions kept in {@code data/as-events} ({@code <king>.jsonl}, rotated
 * {@code <king>.<n>.jsonl}, {@code <king>.days.jsonl}) into the Markdown memory folders, once. The old folder is
 * renamed to {@code as-events-backup}, never deleted.
 */
public final class MemoryMigration {
    public static final String OLD_DIRECTORY = "as-events";
    private static final Pattern SEGMENT = Pattern.compile("([a-zA-Z0-9_-]{1,40})(?:\\.(\\d+))?\\.jsonl");
    private static final Pattern DAYS = Pattern.compile("([a-zA-Z0-9_-]{1,40})\\.days\\.jsonl");
    private static final Gson GSON = new Gson();

    private record OldEvent(String timestamp, String kingId, Long day, String category, String summary) {}

    private MemoryMigration() {}

    /** Converts {@code data/as-events} if present; returns a line describing what happened, or null when there was nothing. */
    public static String convert(Path dataDirectory) throws IOException {
        Path old = dataDirectory.resolve(OLD_DIRECTORY);
        if (!Files.isDirectory(old)) return null;
        Path memory = dataDirectory.resolve(EventJournal.DIRECTORY);
        List<Path> files = new ArrayList<>();
        try (var listing = Files.list(old)) {
            listing.forEach(files::add);
        }
        int converted = 0;
        // Oldest first: day summaries, then the highest-numbered segments, then the current file.
        files.sort(java.util.Comparator.comparingInt(MemoryMigration::age).reversed());
        for (Path file : files) {
            String name = file.getFileName().toString();
            Matcher days = DAYS.matcher(name);
            if (days.matches()) {
                converted += convertDays(file, new EventJournal(memory, days.group(1)).longTerm());
                continue;
            }
            Matcher segment = SEGMENT.matcher(name);
            if (segment.matches()) converted += convertEvents(file, new EventJournal(memory, segment.group(1), Long.MAX_VALUE));
        }
        Path backup = dataDirectory.resolve(OLD_DIRECTORY + "-backup");
        if (Files.exists(backup)) backup = dataDirectory.resolve(OLD_DIRECTORY + "-backup-" + System.currentTimeMillis());
        Files.move(old, backup);
        return "Converted " + converted + " remembered events into " + memory + "; the old journals are kept in " + backup.getFileName() + ".";
    }

    /** Higher is older: summaries first, then segment N..1, then the current journal. */
    private static int age(Path file) {
        String name = file.getFileName().toString();
        if (DAYS.matcher(name).matches()) return Integer.MAX_VALUE;
        Matcher segment = SEGMENT.matcher(name);
        return segment.matches() && segment.group(2) != null ? Integer.parseInt(segment.group(2)) : 0;
    }

    private static int convertEvents(Path file, EventJournal journal) throws IOException {
        int count = 0;
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isBlank()) continue;
                OldEvent event;
                try {
                    event = GSON.fromJson(line, OldEvent.class);
                } catch (JsonParseException torn) {
                    continue;
                }
                if (event == null || event.category() == null || event.summary() == null) continue;
                Instant time;
                try {
                    time = Instant.parse(event.timestamp());
                } catch (RuntimeException unknownTime) {
                    time = Instant.EPOCH;
                }
                journal.append(EventJournal.line(time, event.kingId(), event.day() == null ? 0 : event.day(), event.category(), event.summary()));
                count++;
            }
        }
        return count;
    }

    private static int convertDays(Path file, Path longTerm) throws IOException {
        int count = 0;
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            for (String line; (line = reader.readLine()) != null; ) {
                try {
                    JsonObject day = JsonParser.parseString(line).getAsJsonObject();
                    StringBuilder text = new StringBuilder(day.get("events").getAsInt() + " events:");
                    day.getAsJsonObject("counts").entrySet().forEach(entry -> text.append(' ').append(entry.getKey()).append('=').append(entry.getValue().getAsInt()));
                    day.getAsJsonArray("notable").forEach(notable -> text.append("; ").append(notable.getAsString()));
                    DailySummaries.appendText(day.get("day").getAsLong(), text.toString(), DailySummaries.file(longTerm));
                    count++;
                } catch (RuntimeException torn) {
                    // A torn last line after a crash; the rest is converted.
                }
            }
        }
        return count;
    }
}
