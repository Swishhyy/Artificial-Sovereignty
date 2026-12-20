package com.swishhyy.artificialsovereignty.memory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Appends journal lines on one background thread, in submission order, so the server thread never
 * waits on disk. Lines are built (with their timestamp) by the caller. When the disk falls so far
 * behind that {@link #MAX_PENDING} lines are queued, new lines are dropped and counted rather than
 * growing memory without bound. The executor lives for the JVM so integrated servers can switch worlds.
 */
public final class JournalWriter {
    static final int MAX_PENDING = 10_000;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "artificial-sovereignty-journal");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicLong dropped = new AtomicLong();
    private final Consumer<Exception> onFailure;

    public JournalWriter(Consumer<Exception> onFailure) {
        this.onFailure = onFailure;
    }

    /** Queues one event for {@code <directory>/<kingId>.jsonl}; returns false when it was dropped. */
    public boolean append(Path directory, String kingId, long day, String category, String summary) {
        if (pending.incrementAndGet() > MAX_PENDING) {
            pending.decrementAndGet();
            dropped.incrementAndGet();
            return false;
        }
        String line = EventJournal.line(Instant.now(), kingId, day, category, summary);
        executor.execute(() -> {
            try {
                new EventJournal(directory, kingId).append(line);
            } catch (IOException | RuntimeException failure) {
                onFailure.accept(failure);
            } finally {
                pending.decrementAndGet();
            }
        });
        return true;
    }

    /** Queues a whole-file rewrite (a memory snapshot) after any lines already queued. Written via a temporary file. */
    public void write(Path file, String text) {
        executor.execute(() -> {
            try {
                Files.createDirectories(file.getParent());
                Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
                Files.writeString(temporary, text, java.nio.charset.StandardCharsets.UTF_8);
                Files.move(temporary, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException | RuntimeException failure) {
                onFailure.accept(failure);
            }
        });
    }

    /** Blocks until every queued line has been written; call before the world closes. */
    public void flush() {
        try {
            executor.submit(() -> {}).get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            onFailure.accept(interrupted);
        } catch (ExecutionException impossible) {
            onFailure.accept(impossible);
        }
    }

    /** Lines queued but not yet written. */
    public int pending() {
        return pending.get();
    }

    /** Lines dropped because the queue was full, since the JVM started. */
    public long dropped() {
        return dropped.get();
    }
}
