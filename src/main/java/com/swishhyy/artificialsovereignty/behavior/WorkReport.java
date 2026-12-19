package com.swishhyy.artificialsovereignty.behavior;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Per-template counters for the current revision, shared by all actors. Waiting on an action is not an attempt.
 * A completion is a success that leads to STOP or back to the initial state (one lap of a cyclic template).
 */
public final class WorkReport {
    /** Distinct item IDs tracked per direction; further items are summed under "other". */
    public static final int MAX_TRACKED_ITEMS = 12;
    public static final int MAX_REASON = 160;
    private static final String OTHER_ITEMS = "other";

    private int revision = 1;
    private long successes;
    private long failures;
    private long completions;
    private long completionTicks;
    private long waitingTicks;
    private long timeouts;
    private long navigationFailures;
    private long deaths;
    private long idleTicks;
    private Map<String, Long> produced;
    private Map<String, Long> consumed;
    private String lastFailure;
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

    /** The newest explained failure, so the King sees why actions fail and not only how often. */
    public void recordFailureReason(String state, String reason) {
        String text = state + ": " + (reason == null ? "no reason given" : reason);
        lastFailure = text.length() > MAX_REASON ? text.substring(0, MAX_REASON) : text;
    }

    public void recordNavigationFailure() { navigationFailures++; }

    public void recordDeath() { deaths++; }

    /** Ticks an actor still assigned to this template spent finished or stopped, waiting for new orders. */
    public void recordIdle(long ticks) { idleTicks += Math.max(0, ticks); }

    /** Net inventory change of one action: positive counts were gained (produced), negative were spent. */
    public void recordItems(Map<String, Integer> delta) {
        delta.forEach((item, change) -> {
            if (change > 0) produced = add(produced, item, change);
            else if (change < 0) consumed = add(consumed, item, -change);
        });
    }

    private static Map<String, Long> add(Map<String, Long> counts, String item, long amount) {
        Map<String, Long> result = counts == null ? new TreeMap<>() : counts;
        String key = result.containsKey(item) || result.size() < MAX_TRACKED_ITEMS ? item : OTHER_ITEMS;
        result.merge(key, amount, Long::sum);
        return result;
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
        navigationFailures = deaths = idleTicks = 0;
        produced = consumed = null;
        lastFailure = null;
        failedStates.clear();
    }

    /** This revision's counters without the prior revision, as kept in template history for comparisons. */
    public String totals() {
        return "v" + revision + " success=" + successes + " failure=" + failures
            + (completions == 0 ? "" : " done=" + completions + " avg=" + completionTicks / completions + "t")
            + (timeouts == 0 ? "" : " timeouts=" + timeouts)
            + (waitingTicks == 0 ? "" : " waited=" + waitingTicks + "t")
            + (idleTicks == 0 ? "" : " idle=" + idleTicks + "t")
            + (navigationFailures == 0 ? "" : " navFailures=" + navigationFailures)
            + (deaths == 0 ? "" : " deaths=" + deaths)
            + (produced == null ? "" : " produced=" + produced)
            + (consumed == null ? "" : " consumed=" + consumed);
    }

    public String summary() {
        var worst = failedStates.entrySet().stream().max(Map.Entry.comparingByValue());
        return totals() + worst.map(e -> " most failed=" + e).orElse("")
            + (lastFailure == null ? "" : " last error=" + lastFailure)
            + (previous.isEmpty() ? "" : " prior " + previous);
    }

    @Override public String toString() { return summary(); }
}
