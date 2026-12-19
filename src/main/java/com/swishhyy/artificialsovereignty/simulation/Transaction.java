package com.swishhyy.artificialsovereignty.simulation;

import java.util.Map;
import java.util.TreeMap;

/**
 * One deferred change to the physical world, identified by a UUID so it is applied at most once.
 * Estimated production stays PENDING (never in any inventory) until a loaded check confirms it.
 */
public final class Transaction {
    public enum Kind { PRODUCTION, RECRUITMENT }
    public enum State { PENDING, CONFIRMED, ROLLED_BACK }

    public String id;
    public Kind kind;
    public State state = State.PENDING;
    /** Citizen UUID for production; null for a kingdom-wide recruitment. */
    public String citizen;
    public String template;
    public int revision;
    /** Game time span the estimate covers. */
    public long fromTick, toTick;
    public Map<String, Long> items = new TreeMap<>();
    public Map<String, Long> costs = new TreeMap<>();
    /** What happened on settlement: delivered amounts or the rollback reason. */
    public String note = "";
    public long settledTick = -1;

    public Transaction() {}

    public Transaction(String id, Kind kind, String citizen, String template, int revision, long fromTick, long toTick) {
        this.id = id;
        this.kind = kind;
        this.citizen = citizen;
        this.template = template;
        this.revision = revision;
        this.fromTick = fromTick;
        this.toTick = toTick;
    }

    public long ticks() {
        return Math.max(0, toTick - fromTick);
    }

    public String describe() {
        String who = citizen == null ? "kingdom" : citizen.length() > 8 ? citizen.substring(0, 8) : citizen;
        return switch (kind) {
            case PRODUCTION -> who + " " + template + " ~" + items + (costs.isEmpty() ? "" : " using ~" + costs)
                + " over " + ticks() / 1200 + " min";
            case RECRUITMENT -> "recruit one citizen";
        } + " [" + state.name().toLowerCase(java.util.Locale.ROOT) + (note.isEmpty() ? "" : ": " + note) + "]";
    }
}
