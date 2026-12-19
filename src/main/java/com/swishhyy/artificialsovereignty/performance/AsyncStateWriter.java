package com.swishhyy.artificialsovereignty.performance;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Writes already-serialized snapshots on one background thread. Only the newest pending snapshot
 * is written (older unwritten ones are superseded), and all writes go through the same thread so
 * they never race on the temporary file. The executor lives for the JVM so integrated servers can
 * start and stop many worlds.
 */
public final class AsyncStateWriter {
    @FunctionalInterface
    public interface Sink {
        void write(Path path, String text) throws IOException;
    }

    private record Snapshot(Path path, Supplier<String> text) {}

    private final AtomicReference<Snapshot> pending = new AtomicReference<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "artificial-sovereignty-save");
        thread.setDaemon(true);
        return thread;
    });
    private final Sink sink;
    private final Consumer<Exception> onFailure;
    private volatile int lastWritten;

    public AsyncStateWriter(Sink sink, Consumer<Exception> onFailure) {
        this.sink = sink;
        this.onFailure = onFailure;
    }

    public void submit(Path path, String text) {
        submit(path, () -> text);
    }

    /** Defers turning an immutable snapshot into text to the writer thread. */
    public void submit(Path path, Supplier<String> text) {
        pending.set(new Snapshot(path, text));
        executor.execute(this::drain);
    }

    /** Characters in the last snapshot written, for memory diagnostics; zero before the first write. */
    public int lastWrittenCharacters() {
        return lastWritten;
    }

    /** Submits the snapshot and blocks until it and every earlier write has finished. */
    public void flush(Path path, Supplier<String> text) {
        submit(path, text);
        try {
            executor.submit(() -> {}).get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            onFailure.accept(interrupted);
        } catch (ExecutionException impossible) {
            onFailure.accept(impossible);
        }
    }

    private void drain() {
        Snapshot snapshot = pending.getAndSet(null);
        if (snapshot == null) return;
        try {
            String text = snapshot.text().get();
            sink.write(snapshot.path(), text);
            lastWritten = text.length();
        } catch (IOException | RuntimeException failure) {
            onFailure.accept(failure);
        }
    }
}
