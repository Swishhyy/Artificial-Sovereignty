package com.swishhyy.artificialsovereignty.management;

/**
 * Kingdom-wide emergency. While active, departments with an emergencyTemplate run it instead of their
 * members' assignments, which are restored when it ends. Automatic activation is opt-in by the King.
 */
public final class Emergency {
    public static final int MAX_REASON = 120;
    /** An automatic emergency ends after this many ticks without a new attack on a citizen in the claim. */
    public static final long AUTO_CLEAR_TICKS = 2400;

    public boolean active;
    /** The King allowed attacks on citizens inside the claim to start an emergency. */
    public boolean auto;
    /** True when the running emergency was started automatically, so it also ends automatically. */
    public boolean automatic;
    public String reason;
    public long sinceDay;
    /** Server tick of the last attack that kept an automatic emergency going; resets on restart. */
    public transient long lastIncidentTick;

    public void start(String why, boolean byTrigger, long day) {
        active = true;
        automatic = byTrigger;
        reason = why.length() > MAX_REASON ? why.substring(0, MAX_REASON) : why;
        sinceDay = day;
    }

    public void end() {
        active = false;
        automatic = false;
        reason = null;
    }

    /** True when an automatic emergency has seen no incident for {@link #AUTO_CLEAR_TICKS}. */
    public boolean expired(long tick) {
        return active && automatic && tick - lastIncidentTick >= AUTO_CLEAR_TICKS;
    }

    public String summary() {
        if (!active) return auto ? "none (automatic trigger on)" : "";
        return "ACTIVE since day " + sinceDay + (automatic ? " (automatic)" : "") + ": " + reason;
    }
}
