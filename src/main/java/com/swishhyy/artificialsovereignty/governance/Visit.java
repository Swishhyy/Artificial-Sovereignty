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

    /** Whether a held condition is currently true, as last reported to {@link #started}. */
    public boolean active(String event) {
        return Boolean.TRUE.equals(active.get(event));
    }

    /** Records a held condition without firing, for conditions that only matter on their next change. */
    public void hold(String event, boolean present) {
        active.put(event, present);
    }

    public boolean allow(String event, long tick) {
        Long prior = last.get(event);
        if (prior != null && tick - prior < 100) return false;
        last.put(event, tick);
        return true;
    }
}
