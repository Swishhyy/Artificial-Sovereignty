package com.swishhyy.artificialsovereignty.llm;

import java.util.ArrayDeque;

/** Server-owned rolling rate limit and concurrency budget. Pure Java for testing. */
public final class RequestBudget {
    private final ArrayDeque<Long> starts = new ArrayDeque<>();
    private int active;

    public boolean acquire(long nowMillis, int perMinute, int concurrency) {
        while (!starts.isEmpty() && nowMillis - starts.peekFirst() >= 60_000) starts.removeFirst();
        if (starts.size() >= perMinute || active >= concurrency) return false;
        starts.addLast(nowMillis);
        active++;
        return true;
    }

    public void release() { if (active > 0) active--; }
    public int active() { return active; }
    public void reset() { starts.clear(); active = 0; }
}
