package com.swishhyy.artificialsovereignty.behavior;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-template counters for the current revision, shared by all actors. Waiting on an action is not an attempt.
 * A completion is a success that leads to STOP or back to the initial state (one lap of a cyclic template).
 */
public final class WorkReport {
    private int revision = 1;
    private long successes;
    private long failures;
    private long completions;
    private long completionTicks;
    private long waitingTicks;
    private long timeouts;
    private String previous = "";
    private final Map<String, Long> failedStates = new LinkedHashMap<>();

    public WorkReport() {}

    public WorkReport(int revision) {
        this.revision = Math.max(1, revision);
    }

    public void record(String state, BehaviorInterpreter.Outcome result) {
        switch (result) {
            case SUCCESS -> successes++;
            case FAILURE -> {
                failures++;
                failedStates.merge(state, 1L, Long::sum);
            }
            case RUNNING -> { }
        }
    }

    public void recordCompletion(long ticks) {
        completions++;
        completionTicks += Math.max(0, ticks);
    }

    public void recordWaiting(long ticks) {
        waitingTicks += Math.max(0, ticks);
    }

    public void recordTimeout(String state) {
        timeouts++;
        failedStates.merge(state, 1L, Long::sum);
    }

    public int revision() { return revision; }

    /** Failures and timeouts per state in the current revision, for operator inspection. */
    public Map<String, Long> failedStates() { return java.util.Collections.unmodifiableMap(failedStates); }

    public void revise() {
        revise(revision + 1);
    }

    /** Starts counting a new template revision; the finished revision's totals are kept as "prior". */
    public void revise(int version) {
        previous = totals();
        revision = version;
        successes = failures = completions = completionTicks = waitingTicks = timeouts = 0;
        failedStates.clear();
    }

    private String totals() {
        return "v" + revision + " success=" + successes + " failure=" + failures
            + (completions == 0 ? "" : " done=" + completions + " avg=" + completionTicks / completions + "t")
            + (timeouts == 0 ? "" : " timeouts=" + timeouts)
            + (waitingTicks == 0 ? "" : " waited=" + waitingTicks + "t");
    }

    public String summary() {
        var worst = failedStates.entrySet().stream().max(Map.Entry.comparingByValue());
        return totals() + worst.map(e -> " most failed=" + e).orElse("")
            + (previous.isEmpty() ? "" : " prior " + previous);
    }

    @Override public String toString() { return summary(); }
}
