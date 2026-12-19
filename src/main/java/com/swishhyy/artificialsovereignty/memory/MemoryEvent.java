package com.swishhyy.artificialsovereignty.memory;

/** One remembered event. {@code day} is the simulation day, or {@link #UNKNOWN_DAY} for old journal lines. */
public record MemoryEvent(long day, String category, String summary) {
    public static final long UNKNOWN_DAY = -1;

    public EventImportance importance() {
        return EventImportance.of(category);
    }

    /** Identity used to merge the same event read from memory and from the journal. */
    String key(int summaryLength) {
        return day + "|" + category + "|" + KingdomMemory.truncate(summary, summaryLength);
    }

    @Override public String toString() {
        return (day == UNKNOWN_DAY ? "day ?" : "day " + day) + " " + category + ": " + summary;
    }
}
