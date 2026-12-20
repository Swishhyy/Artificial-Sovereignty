package com.swishhyy.artificialsovereignty.chat;

import java.util.HashMap;
import java.util.Map;

/**
 * Keeps one speaker from flooding chat with the same line: an identical text from the same key is
 * held back for {@code windowTicks}. Keys are King IDs, so the map stays as small as the King list.
 */
public final class RepeatGate {
    private record Last(String text, long tick) {}

    private final long windowTicks;
    private final Map<String, Last> last = new HashMap<>();

    public RepeatGate(long windowTicks) {
        if (windowTicks < 0) throw new IllegalArgumentException("windowTicks must not be negative");
        this.windowTicks = windowTicks;
    }

    /** True when the text may be shown now; a shown text restarts its window. */
    public boolean allow(String key, String text, long tick) {
        Last previous = last.get(key);
        if (previous != null && previous.text().equals(text) && tick >= previous.tick() && tick - previous.tick() < windowTicks) return false;
        last.put(key, new Last(text, tick));
        return true;
    }
}
