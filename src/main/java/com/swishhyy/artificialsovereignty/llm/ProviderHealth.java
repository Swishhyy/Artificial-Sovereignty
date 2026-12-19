package com.swishhyy.artificialsovereignty.llm;

import java.util.Arrays;

/** Outcome counters for one King's route (primary or fallback). Updated from provider threads. */
public final class ProviderHealth {
    /** Successful latencies kept for percentiles. */
    static final int LATENCY_WINDOW = 64;
    private long successes;
    private long failures;
    private int consecutiveFailures;
    private String lastErrorClass = "none";
    private long lastFailureMillis;
    private long successLatencyTotalMillis;
    private final long[] latencies = new long[LATENCY_WINDOW];
    private int latencyCursor;

    public synchronized void recordSuccess(long latencyMillis) {
        successes++;
        consecutiveFailures = 0;
        long latency = Math.max(0, latencyMillis);
        successLatencyTotalMillis += latency;
        latencies[latencyCursor] = latency;
        latencyCursor = (latencyCursor + 1) % LATENCY_WINDOW;
    }

    public synchronized void recordFailure(String errorClass, long nowMillis) {
        failures++;
        consecutiveFailures++;
        lastErrorClass = errorClass;
        lastFailureMillis = nowMillis;
    }

    /** Unhealthy after {@code threshold} consecutive failures, until {@code cooldownMillis} pass without a new one. */
    public synchronized boolean isUnhealthy(long nowMillis, int threshold, long cooldownMillis) {
        return consecutiveFailures >= threshold && nowMillis - lastFailureMillis < cooldownMillis;
    }

    public synchronized int consecutiveFailures() { return consecutiveFailures; }

    /** Latency percentile (1-100) over the last successful requests, or -1 before any success. */
    public synchronized long latencyPercentile(int percentile) {
        int count = (int) Math.min(successes, LATENCY_WINDOW);
        if (count == 0) return -1;
        long[] sorted = Arrays.copyOf(latencies, LATENCY_WINDOW);
        Arrays.sort(sorted, 0, LATENCY_WINDOW);
        // Unfilled slots are zero and sort first; skip them.
        int offset = LATENCY_WINDOW - count;
        return sorted[offset + Math.max(0, (int) Math.ceil(percentile / 100.0 * count) - 1)];
    }

    public synchronized String describe() {
        return "successes=" + successes + " failures=" + failures + " consecutiveFailures=" + consecutiveFailures
            + " lastError=" + lastErrorClass + " averageSuccessLatencyMs="
            + (successes == 0 ? "n/a" : String.valueOf(successLatencyTotalMillis / successes))
            + (successes == 0 ? "" : " p50/p95Ms=" + latencyPercentile(50) + "/" + latencyPercentile(95));
    }
}
