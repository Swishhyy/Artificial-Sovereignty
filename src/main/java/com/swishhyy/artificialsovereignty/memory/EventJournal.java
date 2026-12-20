package com.swishhyy.artificialsovereignty.memory;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Append-only human-readable event history. Stored in the current world data directory. A journal
 * that reaches {@link #ROTATE_BYTES} is renamed to {@code <king>.1.jsonl} and older segments shift up. Segments
 * past the kingdom's detailed-memory cap ({@link MemorySettings}) are folded into permanent
 * {@link DailySummaries} and deleted, so disk use stays bounded and old days are still remembered in brief.
 */
public final class EventJournal {
    /** Subdirectory of the world's data directory holding one journal per King. */
    public static final String DIRECTORY = "as-events";
    static final long ROTATE_BYTES = 4L * 1024 * 1024;
    /** Highest segment index looked for when shifting, far above any configured cap. */
    private static final int MAX_SEGMENT_SCAN = 10_000;
    private static final Gson GSON = new Gson();
    private final Path logFile;
    private final String kingId;
    private final long rotateBytes;
    private final int keptSegments;

    /** {@code day} is null in lines written before journals recorded the simulation day. */
    public record Event(String timestamp, String kingId, Long day, String category, String summary) {}

    /** The last complete lines of a journal; {@code truncated} when older lines were not read. */
    public record Tail(List<Event> events, int unreadable, boolean truncated) {}

    public EventJournal(Path directory, String kingId) {
        this(directory, kingId, ROTATE_BYTES, MemorySettings.active().detailedBytes());
    }

    /** A journal rotated at {@code rotateBytes} that keeps about {@code detailedBytes} of detailed events. */
    public EventJournal(Path directory, String kingId, long rotateBytes, long detailedBytes) {
        if (kingId == null || !kingId.matches("[a-zA-Z0-9_-]{1,40}")) {
            throw new IllegalArgumentException("Unsafe king ID");
        }
        this.kingId = kingId;
        this.rotateBytes = rotateBytes;
        keptSegments = (int) Math.max(1, Math.min(MAX_SEGMENT_SCAN - 1, detailedBytes / rotateBytes - 1));
        logFile = directory.resolve(kingId + ".jsonl");
    }

    public void append(String kingId, long day, String category, String summary) throws IOException {
        append(line(Instant.now(), kingId, day, category, summary));
    }

    /** One journal line; build it when the event happens so a queued write keeps the event's time. */
    public static String line(Instant time, String kingId, long day, String category, String summary) {
        return GSON.toJson(new Event(time.toString(), kingId, day, category, summary)) + "\n";
    }

    /** Appends a line from {@link #line}, rotating first when the journal has reached its size limit. */
    public synchronized void append(String line) throws IOException {
        Files.createDirectories(logFile.getParent());
        if (Files.exists(logFile) && Files.size(logFile) >= rotateBytes) rotate();
        Files.writeString(logFile, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private void rotate() throws IOException {
        int highest = highestSegment();
        for (int index = highest; index >= 1; index--) Files.move(segment(index), segment(index + 1));
        Files.move(logFile, segment(1));
        // Oldest first, so daily summaries stay in day order. A lowered cap trims several at once.
        for (int index = highest + 1; index > keptSegments; index--) {
            DailySummaries.fold(segment(index), DailySummaries.file(logFile));
            Files.delete(segment(index));
        }
    }

    private int highestSegment() {
        int highest = 0;
        while (highest < MAX_SEGMENT_SCAN && Files.exists(segment(highest + 1))) highest++;
        return highest;
    }

    /**
     * Searches the whole history for a recall: daily summaries of folded days, then every detailed segment and the
     * current file, streamed line by line, keeping the newest {@code query.limit()} matches. Events written before
     * {@code floor} (a successor's memory reset) are skipped, and so are all daily summaries when there is a floor.
     * Reads up to the detailed-memory cap from disk, so call it off the server thread.
     */
    public synchronized Tail search(RecallQuery query, Instant floor) throws IOException {
        java.util.ArrayDeque<Event> newest = new java.util.ArrayDeque<>();
        int unreadable = 0;
        if (floor == null) for (DailySummaries.Day day : DailySummaries.read(DailySummaries.file(logFile)))
            keep(newest, query, new Event(Instant.EPOCH.toString(), kingId, day.day(), "day_summary",
                KingdomMemory.truncate(day.text(), KingdomMemory.MAX_SUMMARY)));
        List<Path> files = new ArrayList<>();
        for (int index = highestSegment(); index >= 1; index--) files.add(segment(index));
        if (Files.exists(logFile)) files.add(logFile);
        for (Path file : files) {
            try (java.io.BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                for (String line; (line = reader.readLine()) != null; ) {
                    if (line.isBlank()) continue;
                    Event event = DailySummaries.parse(line);
                    if (event == null) unreadable++;
                    else if (floor == null || event.timestamp() != null && !event.timestamp().isEmpty()
                        && Instant.parse(event.timestamp()).compareTo(floor) >= 0) keep(newest, query, event);
                }
            } catch (java.nio.file.NoSuchFileException rotatedAway) {
                // Folded into the daily summaries while this search ran.
            } catch (java.time.format.DateTimeParseException badTime) {
                unreadable++;
            }
        }
        return new Tail(new ArrayList<>(newest), unreadable, false);
    }

    private static void keep(java.util.ArrayDeque<Event> newest, RecallQuery query, Event event) {
        MemoryEvent candidate = new MemoryEvent(event.day() == null ? MemoryEvent.UNKNOWN_DAY : event.day(), event.category(), event.summary());
        if (!query.matches(candidate)) return;
        newest.addLast(event);
        if (newest.size() > query.limit()) newest.removeFirst();
    }

    /** Rotated segment {@code index}, 1 being the newest; king IDs cannot contain dots, so names never collide. */
    Path segment(int index) {
        return logFile.resolveSibling(kingId + "." + index + ".jsonl");
    }

    /**
     * Reads at most {@code maxBytes} from the end of the journal, never the whole file. */
    public synchronized Tail tail(int maxBytes) throws IOException {
        long currentSize = Files.exists(logFile) ? Files.size(logFile) : 0;
        String text = currentSize > 0 ? read(logFile, maxBytes) : "";
        boolean partial = currentSize > maxBytes;
        boolean truncated = partial || Files.exists(segment(1));
        if (currentSize < maxBytes && Files.exists(segment(1))) {
            long remaining = maxBytes - currentSize;
            long previousSize = Files.size(segment(1));
            text = read(segment(1), (int) remaining) + text;
            partial = previousSize > remaining;
            truncated = partial || Files.exists(segment(2));
        }
        if (text.isEmpty()) return new Tail(List.of(), 0, false);
        // Reading began mid-file: the first line is partial.
        if (partial) {
            int firstBreak = text.indexOf('\n');
            text = firstBreak < 0 ? "" : text.substring(firstBreak + 1);
        }
        List<Event> events = new ArrayList<>();
        int unreadable = 0;
        for (String line : text.split("\n")) {
            if (line.isBlank()) continue;
            try {
                Event event = GSON.fromJson(line, Event.class);
                if (event == null || event.category() == null || event.summary() == null) unreadable++;
                else events.add(event);
            } catch (JsonParseException malformed) {
                unreadable++;
            }
        }
        return new Tail(events, unreadable, truncated);
    }

    private static String read(Path file, int maxBytes) throws IOException {
        try (SeekableByteChannel channel = Files.newByteChannel(file, StandardOpenOption.READ)) {
            long start = Math.max(0, channel.size() - maxBytes);
            ByteBuffer buffer = ByteBuffer.allocate((int) (channel.size() - start));
            channel.position(start);
            while (buffer.hasRemaining() && channel.read(buffer) > 0) {}
            return new String(buffer.array(), 0, buffer.position(), StandardCharsets.UTF_8);
        }
    }
}
