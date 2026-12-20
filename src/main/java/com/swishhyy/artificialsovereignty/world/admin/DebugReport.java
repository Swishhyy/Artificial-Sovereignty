package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.memory.EventJournal;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Plain-text debug report: a readable per-King event timeline an operator can send for diagnosis. Minecraft-free. */
public final class DebugReport {
    /** Journal bytes read per King; enough for a long session without reading whole journals. */
    public static final int JOURNAL_BYTES = 512 * 1024;

    private DebugReport() {}

    /** Category counts, then one line per event, oldest first. */
    public static String timeline(String kingId, EventJournal.Tail tail) {
        Map<String, Integer> counts = new TreeMap<>();
        for (var event : tail.events()) counts.merge(event.category(), 1, Integer::sum);
        StringBuilder out = new StringBuilder("== Events for ").append(kingId).append(" (").append(tail.events().size()).append(" events");
        if (tail.truncated()) out.append(", older events omitted");
        if (tail.unreadable() > 0) out.append(", ").append(tail.unreadable()).append(" unreadable lines");
        out.append(")\nCounts: ").append(counts).append('\n');
        for (var event : tail.events())
            out.append('[').append(event.timestamp()).append("] day ").append(event.day() == null ? "?" : event.day())
                .append(' ').append(event.category()).append(": ").append(event.summary()).append('\n');
        return out.toString();
    }

    /** Joins titled sections into the report text. */
    public static String document(String header, List<Map.Entry<String, String>> sections) {
        StringBuilder out = new StringBuilder(header).append('\n');
        for (var section : sections) out.append("\n##### ").append(section.getKey()).append(" #####\n").append(section.getValue()).append('\n');
        return out.toString();
    }
}
