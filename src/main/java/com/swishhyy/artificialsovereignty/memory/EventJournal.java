package com.swishhyy.artificialsovereignty.memory;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

/** Append-only human-readable event history. World-scoped storage integration is still pending. */
public final class EventJournal {
    private static final Gson GSON = new Gson();
    private final Path logFile;

    public record Event(String timestamp, String kingId, String category, String summary) {}

    public EventJournal(Path directory, String kingId) {
        if (kingId == null || !kingId.matches("[a-zA-Z0-9_-]{1,40}")) {
            throw new IllegalArgumentException("Unsafe king ID");
        }
        logFile = directory.resolve(kingId + ".jsonl");
    }

    public synchronized void append(String kingId, String category, String summary) throws IOException {
        Files.createDirectories(logFile.getParent());
        Files.writeString(logFile,
            GSON.toJson(new Event(Instant.now().toString(), kingId, category, summary)) + "\n",
            StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
