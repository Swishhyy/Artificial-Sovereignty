package com.swishhyy.artificialsovereignty.economy;

/**
 * A King's standing request to move materials to a storage or project; citizens running
 * deliver_request work it off one real haul at a time.
 */
public final class MaterialRequest {
    public String item;
    public int count;
    public int delivered;
    /** A storage name or project:&lt;id&gt;. */
    public String to;
    /** Optional source storage; null lets the hauler pick the indexed storage holding the most. */
    public String from;
    public int priority;
    public long createdDay;

    public int remaining() {
        return Math.max(0, count - delivered);
    }

    public String summary(String id) {
        return id + ": " + delivered + "/" + count + " " + item + " to " + to + (from == null ? "" : " from " + from)
            + (priority == 0 ? "" : " priority " + priority);
    }
}
