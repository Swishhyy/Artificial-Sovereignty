package com.swishhyy.artificialsovereignty.governance;

import java.util.HashMap;
import java.util.Map;

/** One player's current visit to one claim. Held conditions fire on transition only. */
public final class Visit {
    public boolean entered;
    private final Map<String, Boolean> active = new HashMap<>();
    private final Map<String, Long> last = new HashMap<>();

    public boolean started(String event, boolean present, long tick) {
        boolean wasActive = Boolean.TRUE.equals(active.put(event, present));
        return present && !wasActive && allow(event, tick);
    }

    public boolean allow(String event, long tick) {
        Long prior = last.get(event);
        if (prior != null && tick - prior < 100) return false;
        last.put(event, tick);
        return true;
    }
}
