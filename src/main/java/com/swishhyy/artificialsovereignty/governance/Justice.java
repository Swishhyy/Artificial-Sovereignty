package com.swishhyy.artificialsovereignty.governance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Criminal records produced by law enforcement, keyed by player UUID. Wanted status and fines
 * are records and demands; they grant no attack rights and never move items by themselves.
 */
public final class Justice {
    public static final int MAX_RECORDS = 256;
    public static final int RECENT_OFFENSES = 10;
    public static final int MAX_FINE_OWED = 256;

    public record Offense(long day, String law, String event, int severity, String response) {
        @Override public String toString() {
            return "d" + day + " " + law + " (" + event + ", severity " + severity + ", " + response + ")";
        }
    }

    public static final class CriminalRecord {
        public String name = "";
        public int total;
        public int maxSeverity;
        public long lastDay;
        public Map<String, Integer> lawCounts = new TreeMap<>();
        public List<Offense> recent = new ArrayList<>();
        public long wantedUntilDay = -1;
        public int fineOwed;
    }

    private Map<String, CriminalRecord> records = new LinkedHashMap<>();

    public CriminalRecord record(String uuid, String name, Offense offense) {
        CriminalRecord record = records.get(uuid);
        if (record == null) {
            if (records.size() >= MAX_RECORDS) evictOldest();
            record = new CriminalRecord();
            records.put(uuid, record);
        }
        record.name = name;
        record.total++;
        record.maxSeverity = Math.max(record.maxSeverity, offense.severity());
        record.lastDay = Math.max(record.lastDay, offense.day());
        record.lawCounts.merge(offense.law(), 1, Integer::sum);
        if (record.recent.size() >= RECENT_OFFENSES) record.recent.removeFirst();
        record.recent.add(offense);
        return record;
    }

    public CriminalRecord get(String uuid) {
        return records.get(uuid);
    }

    public void declareWanted(String uuid, long untilDay) {
        CriminalRecord record = records.get(uuid);
        if (record != null) record.wantedUntilDay = Math.max(record.wantedUntilDay, untilDay);
    }

    public boolean wanted(String uuid, long day) {
        CriminalRecord record = records.get(uuid);
        return record != null && record.wantedUntilDay >= day;
    }

    public void demandFine(String uuid, int bread) {
        CriminalRecord record = records.get(uuid);
        if (record != null) record.fineOwed = Math.min(MAX_FINE_OWED, record.fineOwed + bread);
    }

    public int fineOwed(String uuid) {
        CriminalRecord record = records.get(uuid);
        return record == null ? 0 : record.fineOwed;
    }

    public void settleFine(String uuid) {
        CriminalRecord record = records.get(uuid);
        if (record != null) record.fineOwed = 0;
    }

    /** Lifts wanted status and outstanding fines; the offense history stays. */
    public void pardon(String uuid) {
        CriminalRecord record = records.get(uuid);
        if (record == null) return;
        record.wantedUntilDay = -1;
        record.fineOwed = 0;
    }

    public void clear(String uuid) {
        records.remove(uuid);
    }

    /** Accepts a UUID, "player:UUID" or a last-known player name (case-insensitive). Null when unknown. */
    public String resolve(String subject) {
        String key = subject.startsWith("player:") ? subject.substring(7) : subject;
        if (records.containsKey(key)) return key;
        String lower = key.toLowerCase(Locale.ROOT);
        List<String> matches = new java.util.ArrayList<>();
        for (var entry : records.entrySet())
            if (entry.getValue().name.toLowerCase(Locale.ROOT).equals(lower)) matches.add(entry.getKey());
        // Names can change hands; never guess which player a shared name means.
        if (matches.size() > 1) throw new IllegalArgumentException("Name " + key + " matches several players; use one of "
            + matches.stream().map(uuid -> "player:" + uuid).toList());
        return matches.isEmpty() ? null : matches.getFirst();
    }

    private void evictOldest() {
        records.entrySet().stream().min(Comparator.comparingLong(e -> e.getValue().lastDay))
            .map(Map.Entry::getKey).ifPresent(records::remove);
    }

    public String summary(long day, int limit, int offensesPerRecord) {
        StringBuilder text = new StringBuilder();
        records.entrySet().stream()
            .sorted(Comparator.comparingLong((Map.Entry<String, CriminalRecord> e) -> e.getValue().lastDay).reversed())
            .limit(limit)
            .forEach(e -> {
                CriminalRecord record = e.getValue();
                List<Offense> latest = record.recent.subList(Math.max(0, record.recent.size() - offensesPerRecord), record.recent.size());
                text.append(record.name).append(" player:").append(e.getKey())
                    .append(" offenses ").append(record.total).append(" by law ").append(record.lawCounts)
                    .append(" max severity ").append(record.maxSeverity).append(" latest ").append(latest);
                if (record.wantedUntilDay >= day) text.append(" WANTED until day ").append(record.wantedUntilDay);
                if (record.fineOwed > 0) text.append(" fine owed ").append(record.fineOwed).append(" bread");
                text.append(" | ");
            });
        return text.toString();
    }
}
