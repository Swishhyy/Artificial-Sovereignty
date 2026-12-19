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

/** Append-only human-readable event history. Stored in the current world data directory. */
public final class EventJournal {
    /** Subdirectory of the world's data directory holding one journal per King. */
    public static final String DIRECTORY = "as-events";
    private static final Gson GSON = new Gson();
    private final Path logFile;

    /** {@code day} is null in lines written before journals recorded the simulation day. */
    public record Event(String timestamp, String kingId, Long day, String category, String summary) {}

    /** The last complete lines of a journal; {@code truncated} when older lines were not read. */
    public record Tail(List<Event> events, int unreadable, boolean truncated) {}

    public EventJournal(Path directory, String kingId) {
        if (kingId == null || !kingId.matches("[a-zA-Z0-9_-]{1,40}")) {
            throw new IllegalArgumentException("Unsafe king ID");
        }
        logFile = directory.resolve(kingId + ".jsonl");
    }

    public synchronized void append(String kingId, long day, String category, String summary) throws IOException {
        Files.createDirectories(logFile.getParent());
        Files.writeString(logFile,
            GSON.toJson(new Event(Instant.now().toString(), kingId, day, category, summary)) + "\n",
            StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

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
        if (!Files.exists(logFile)) return new Tail(List.of(), 0, false);
        String text;
        long start;
        try (SeekableByteChannel channel = Files.newByteChannel(logFile, StandardOpenOption.READ)) {
            start = Math.max(0, channel.size() - maxBytes);
            ByteBuffer buffer = ByteBuffer.allocate((int) (channel.size() - start));
            channel.position(start);
            while (buffer.hasRemaining() && channel.read(buffer) > 0) {}
            text = new String(buffer.array(), 0, buffer.position(), StandardCharsets.UTF_8);
        }
        // Reading began mid-file: the first line is partial.
        if (start > 0) {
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
        return new Tail(events, unreadable, start > 0);
    }
}
