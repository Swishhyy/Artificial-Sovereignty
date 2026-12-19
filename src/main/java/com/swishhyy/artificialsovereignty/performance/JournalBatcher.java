package com.swishhyy.artificialsovereignty.performance;

import com.swishhyy.artificialsovereignty.memory.EventJournal;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Moves journal appends off the server thread. Events are stamped when they happen, queued, and
 * written in order by one background thread with one append per King journal per batch.
 * The executor lives for the JVM so integrated servers can open many worlds.
 */
public final class JournalBatcher {
    private record Entry(Path directory, String kingId, EventJournal.Event event) {}
    private record Journal(Path directory, String kingId) {}

    private final ConcurrentLinkedQueue<Entry> queue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean scheduled = new AtomicBoolean();
    private final AtomicInteger queued = new AtomicInteger();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "artificial-sovereignty-journal");
        thread.setDaemon(true);
        return thread;
    });
    private final Consumer<Exception> onFailure;

    public JournalBatcher(Consumer<Exception> onFailure) {
        this.onFailure = onFailure;
    }

    public void append(Path directory, String kingId, long day, String category, String summary) {
        queue.add(new Entry(directory, kingId, new EventJournal.Event(Instant.now().toString(), kingId, day, category, summary)));
        queued.incrementAndGet();
        if (scheduled.compareAndSet(false, true)) executor.execute(this::drain);
    }

    /** Events not yet written. */
    public int pending() {
        return queued.get();
    }

    /** Blocks until every queued event has been written. */
    public void flush() {
        try {
            executor.submit(this::drain).get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            onFailure.accept(interrupted);
        } catch (ExecutionException impossible) {
            onFailure.accept(impossible);
        }
    }

    private void drain() {
        scheduled.set(false);
        Map<Journal, List<EventJournal.Event>> batches = new LinkedHashMap<>();
        for (Entry entry; (entry = queue.poll()) != null; ) {
            queued.decrementAndGet();
            batches.computeIfAbsent(new Journal(entry.directory(), entry.kingId()), ignored -> new ArrayList<>()).add(entry.event());
        }
        for (var batch : batches.entrySet()) {
            try {
                new EventJournal(batch.getKey().directory(), batch.getKey().kingId()).appendAll(batch.getValue());
            } catch (IOException | RuntimeException failure) {
                onFailure.accept(failure);
            }
        }
    }
}
