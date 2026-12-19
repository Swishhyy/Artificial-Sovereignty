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
 * that reaches {@link #ROTATE_BYTES} is renamed to {@code <king>.1.jsonl} (older segments shift up,
 * the oldest beyond {@link #KEPT_SEGMENTS} is deleted), so disk use stays bounded.
 */
public final class EventJournal {
    /** Subdirectory of the world's data directory holding one journal per King. */
    public static final String DIRECTORY = "as-events";
    static final long ROTATE_BYTES = 4L * 1024 * 1024;
    static final int KEPT_SEGMENTS = 3;
    private static final Gson GSON = new Gson();
    private final Path logFile;
    private final String kingId;
    private final long rotateBytes;

    /** {@code day} is null in lines written before journals recorded the simulation day. */
    public record Event(String timestamp, String kingId, Long day, String category, String summary) {}

    /** The last complete lines of a journal; {@code truncated} when older lines were not read. */
    public record Tail(List<Event> events, int unreadable, boolean truncated) {}

    public EventJournal(Path directory, String kingId) {
        this(directory, kingId, ROTATE_BYTES);
    }

    /** A journal rotated at {@code rotateBytes}; the public constructor uses {@link #ROTATE_BYTES}. */
    public EventJournal(Path directory, String kingId, long rotateBytes) {
        if (kingId == null || !kingId.matches("[a-zA-Z0-9_-]{1,40}")) {
            throw new IllegalArgumentException("Unsafe king ID");
        }
        this.kingId = kingId;
        this.rotateBytes = rotateBytes;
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
        Files.deleteIfExists(segment(KEPT_SEGMENTS));
        for (int index = KEPT_SEGMENTS - 1; index >= 1; index--)
            if (Files.exists(segment(index))) Files.move(segment(index), segment(index + 1));
        Files.move(logFile, segment(1));
    }

    /** Rotated segment {@code index}, 1 being the newest; king IDs cannot contain dots, so names never collide. */
    Path segment(int index) {
        return logFile.resolveSibling(kingId + "." + index + ".jsonl");
    }

    /**
     * Reads at most {@code maxBytes} from the end of the journal, never the whole file. When the
     * current file is shorter (it was just rotated), the rest is read from the newest rotated segment.
     */
    /** Appends already-stamped events in order with one write; used by the batched journal writer. */
    public synchronized void appendAll(List<Event> events) throws IOException {
        if (events.isEmpty()) return;
        StringBuilder lines = new StringBuilder();
        for (Event event : events) lines.append(GSON.toJson(event)).append('\n');
        Files.createDirectories(logFile.getParent());
        Files.writeString(logFile, lines, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** Reads at most {@code maxBytes} from the end of the journal, never the whole file. */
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
