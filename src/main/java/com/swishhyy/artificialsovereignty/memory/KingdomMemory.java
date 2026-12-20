package com.swishhyy.artificialsovereignty.memory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Layered bounded memory of one kingdom: a rolling buffer of every recent event, a long-term log of
 * notable and critical events that survives the buffer, and the answer to the King's last recall.
 * Per-day counts live in {@link Chronicle}; the full history stays in the on-disk {@link EventJournal}.
 */
public final class KingdomMemory {
    public static final int RECENT_EVENTS = 48;
    public static final int LONG_TERM_EVENTS = 96;
    /** Critical events may fill at most this many long-term slots, so notable events always fit. */
    public static final int MAX_CRITICAL_EVENTS = LONG_TERM_EVENTS * 3 / 4;
    public static final int MAX_SUMMARY = 240;
    public static final int MAX_RECALL_NOTE = 3000;
    /** Character budget of the "recent events" digest in a review. */
    public static final int DIGEST_CHARACTERS = 2000;
    /** Share of a digest reserved for routine counts so important events always get most of it. */
    private static final int ROUTINE_SHARE_DIVISOR = 4;
    /** Room kept for the "(N older important events; use recall)" line. */
    private static final int OMITTED_NOTE_RESERVE = 48;

    private List<MemoryEvent> recent = new ArrayList<>();
    private List<MemoryEvent> longTerm = new ArrayList<>();
    private String recallNote = "";
    /** Generation this memory belongs to; 0 until first seen, so saves from before this class do not reset. */
    private int generation;
    /** Journal lines written before this instant belong to a reign whose history was not inherited. */
    private String historyFloor;

    public void record(long day, String category, String summary) {
        MemoryEvent event = new MemoryEvent(day, category, truncate(summary, MAX_SUMMARY));
        recent.add(event);
        while (recent.size() > RECENT_EVENTS) recent.removeFirst();
        if (event.importance() != EventImportance.ROUTINE) {
            longTerm.add(event);
            compact();
        }
    }

    /**
     * Until the long-term log fits, evicts from the lowest importance present (critical events once they
     * exceed their share), taking the oldest event of that tier's most numerous category so one
     * frequent category cannot push rarer ones out.
     */
    private void compact() {
        while (longTerm.size() > LONG_TERM_EVENTS) {
            long critical = longTerm.stream().filter(event -> event.importance() == EventImportance.CRITICAL).count();
            EventImportance tier = critical > MAX_CRITICAL_EVENTS ? EventImportance.CRITICAL
                : longTerm.stream().map(MemoryEvent::importance).min(Enum::compareTo).orElseThrow();
            Map<String, Integer> counts = new HashMap<>();
            for (MemoryEvent event : longTerm) if (event.importance() == tier) counts.merge(event.category(), 1, Integer::sum);
            String crowded = Collections.max(counts.entrySet(), Map.Entry.comparingByValue()).getKey();
            for (int i = 0; i < longTerm.size(); i++)
                if (longTerm.get(i).importance() == tier && longTerm.get(i).category().equals(crowded)) {
                    longTerm.remove(i);
                    break;
                }
        }
    }

    /**
     * Resets memory when a new sovereign takes over. The new King starts without the previous
     * King's recent impressions or recall answer; civilization history is kept only when inherited.
     * Idempotent: returns false when {@code currentGeneration} was already seen.
     */
    public boolean onSuccession(int currentGeneration, boolean inheritHistory, Instant now) {
        if (generation == currentGeneration) return false;
        boolean first = generation == 0;
        generation = currentGeneration;
        if (first) return false;
        recent.clear();
        recallNote = "";
        if (!inheritHistory) {
            longTerm.clear();
            historyFloor = now.toString();
        }
        return true;
    }

    /** Recent important events (from the long-term log) and routine counts, within {@code budget} characters. */
    public String digest(int budget) {
        String routine = routineCounts();
        routine = truncate(routine, budget / ROUTINE_SHARE_DIVISOR);
        int remaining = budget - routine.length() - OMITTED_NOTE_RESERVE;
        List<String> lines = new ArrayList<>();
        int used = 0;
        int index = longTerm.size() - 1;
        for (; index >= 0; index--) {
            String line = longTerm.get(index).toString();
            if (used + line.length() + 1 > remaining) break;
            lines.addFirst(line);
            used += line.length() + 1;
        }
        StringBuilder text = new StringBuilder();
        if (index >= 0) text.append("(").append(index + 1).append(" older important events; use recall)\n");
        for (String line : lines) text.append(line).append('\n');
        text.append(routine);
        return truncate(text.toString(), budget);
    }

    private String routineCounts() {
        Map<String, Integer> counts = new TreeMap<>();
        long since = Long.MAX_VALUE;
        for (MemoryEvent event : recent)
            if (event.importance() == EventImportance.ROUTINE) {
                counts.merge(event.category(), 1, Integer::sum);
                since = Math.min(since, event.day());
            }
        if (counts.isEmpty()) return "";
        StringBuilder text = new StringBuilder("routine since day ").append(since).append(":");
        counts.forEach((category, count) -> text.append(' ').append(category).append(" x").append(count));
        return text.toString();
    }

    public List<MemoryEvent> events() {
        List<MemoryEvent> all = new ArrayList<>(longTerm);
        all.addAll(recent);
        return all;
    }

    public String recallNote() {
        return recallNote == null ? "" : recallNote;
    }

    public void setRecallNote(String note) {
        recallNote = truncate(note, MAX_RECALL_NOTE);
    }

    /** Null when the whole journal belongs to this kingdom's remembered history. */
    public Instant historyFloor() {
        return historyFloor == null ? null : Instant.parse(historyFloor);
    }

    static String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() > max ? value.substring(0, max) : value;
    }
}
