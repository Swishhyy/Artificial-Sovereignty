package com.swishhyy.artificialsovereignty.llm;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turn order for the shared request slots: the King that has waited longest for a slot gets the next one, so a slow
 * or often-correcting King cannot starve the others. A King that stops asking loses its place after
 * {@link #STALE_MILLIS}. Minecraft-free.
 */
public final class RequestQueue {
    /** A King that has not asked for this long is assumed to have stopped waiting. */
    static final long STALE_MILLIS = 30_000;

    private record Waiter(long since, long lastAsked) {}

    private final Map<String, Waiter> waiting = new LinkedHashMap<>();

    /** Records that {@code id} wants a slot now; true when it is first in line (or alone). */
    public synchronized boolean myTurn(String id, long nowMillis) {
        waiting.values().removeIf(waiter -> nowMillis - waiter.lastAsked() > STALE_MILLIS);
        Waiter mine = waiting.get(id);
        waiting.put(id, new Waiter(mine == null ? nowMillis : mine.since(), nowMillis));
        String first = id;
        long earliest = waiting.get(id).since();
        for (var entry : waiting.entrySet())
            if (entry.getValue().since() < earliest) {
                earliest = entry.getValue().since();
                first = entry.getKey();
            }
        return first.equals(id);
    }

    /** {@code id} got its slot and leaves the line. */
    public synchronized void served(String id) {
        waiting.remove(id);
    }
}
