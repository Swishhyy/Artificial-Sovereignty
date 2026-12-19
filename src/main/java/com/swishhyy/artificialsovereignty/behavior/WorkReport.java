package com.swishhyy.artificialsovereignty.behavior;

import java.util.LinkedHashMap;
import java.util.Map;

/** Per-template counters shared by all actors. Waiting on an action is not an attempt. */
public final class WorkReport {
    private int revision = 1;
    private long successes;
    private long failures;
    private String previous = "";
    private final Map<String, Long> failedStates = new LinkedHashMap<>();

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

    public void revise() {
        previous = totals();
        revision++;
        successes = failures = 0;
        failedStates.clear();
    }

    private String totals() {
        return "v" + revision + " success=" + successes + " failure=" + failures;
    }

    public String summary() {
        var worst = failedStates.entrySet().stream().max(Map.Entry.comparingByValue());
        return totals() + worst.map(e -> " most failed=" + e).orElse("")
            + (previous.isEmpty() ? "" : " prior " + previous);
    }

    @Override public String toString() { return summary(); }
}
