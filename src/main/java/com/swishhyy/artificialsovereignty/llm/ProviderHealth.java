package com.swishhyy.artificialsovereignty.llm;

/** Outcome counters for one King's route (primary or fallback). Updated from provider threads. */
public final class ProviderHealth {
    private long successes;
    private long failures;
    private int consecutiveFailures;
    private String lastErrorClass = "none";
    private long lastFailureMillis;
    private long successLatencyTotalMillis;

    public synchronized void recordSuccess(long latencyMillis) {
        successes++;
        consecutiveFailures = 0;
        successLatencyTotalMillis += Math.max(0, latencyMillis);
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

    public synchronized String describe() {
        return "successes=" + successes + " failures=" + failures + " consecutiveFailures=" + consecutiveFailures
            + " lastError=" + lastErrorClass + " averageSuccessLatencyMs="
            + (successes == 0 ? "n/a" : String.valueOf(successLatencyTotalMillis / successes));
    }
}
