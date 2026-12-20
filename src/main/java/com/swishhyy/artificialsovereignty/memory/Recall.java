package com.swishhyy.artificialsovereignty.memory;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Answers a recall query from memory plus a bounded journal tail, as a note for the King's next review. */
public final class Recall {
    private Recall() {}

    public static String answer(RecallQuery query, KingdomMemory memory, EventJournal.Tail journal) {
        // Memory first: events only memory still holds are older than the journal tail, which matters for same-day ties.
        Map<String, MemoryEvent> merged = new LinkedHashMap<>();
        for (MemoryEvent event : memory.events()) merged.putIfAbsent(event.key(KingdomMemory.MAX_SUMMARY), event);
        int unreadable = journal.unreadable();
        Instant floor = memory.historyFloor();
        for (EventJournal.Event line : journal.events()) {
            if (floor != null) {
                Instant written = timestamp(line);
                if (written == null) {
                    unreadable++;
                    continue;
                }
                if (written.isBefore(floor)) continue;
            }
            MemoryEvent event = new MemoryEvent(line.day() == null ? MemoryEvent.UNKNOWN_DAY : line.day(),
                line.category(), KingdomMemory.truncate(line.summary(), KingdomMemory.MAX_SUMMARY));
            merged.putIfAbsent(event.key(KingdomMemory.MAX_SUMMARY), event);
        }
        List<MemoryEvent> matches = new ArrayList<>();
        for (MemoryEvent event : merged.values()) if (query.matches(event)) matches.add(event);
        matches.sort(Comparator.comparingLong(MemoryEvent::day));
        List<MemoryEvent> shown = matches.subList(Math.max(0, matches.size() - query.limit()), matches.size());
        StringBuilder note = new StringBuilder("recall ").append(query).append(": ").append(matches.size())
            .append(" matches, showing the newest ").append(shown.size());
        if (journal.truncated()) note.append("; only the most recent journal was searched");
        if (unreadable > 0) note.append("; ").append(unreadable).append(" unreadable journal lines skipped");
        note.append('\n');
        for (MemoryEvent event : shown) note.append(event).append('\n');
        return KingdomMemory.truncate(note.toString(), KingdomMemory.MAX_RECALL_NOTE);
    }

    private static Instant timestamp(EventJournal.Event line) {
        if (line.timestamp() == null) return null;
        try {
            return Instant.parse(line.timestamp());
        } catch (DateTimeParseException invalid) {
            return null;
        }
    }
}
