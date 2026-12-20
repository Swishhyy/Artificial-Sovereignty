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
    public static final int MAX_RESTITUTION_OWED = 256;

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
        /** Day the oldest unpaid fine was demanded, for administrator-configured expiry. */
        public long fineDay = -1;
        /** Item ID to count owed back to the kingdom; null when nothing is owed (and in older saves). */
        public Map<String, Integer> restitution;
        public long exiledUntilDay = -1;
        /** Last day of a detention sentence; -1 when not detained. */
        public long detainedUntilDay = -1;
        /** Stopped by an officer and told to surrender; cleared by surrender, trial or pardon. */
        public boolean arrested;
    }

    private Map<String, CriminalRecord> records = new LinkedHashMap<>();
    /** Citizen UUID to the last day of its detention; null in older saves. */
    private Map<String, Long> citizenDetentions;

    public void detainCitizen(String uuid, long untilDay) {
        if (citizenDetentions == null) citizenDetentions = new LinkedHashMap<>();
        citizenDetentions.merge(uuid, untilDay, Math::max);
    }

    public boolean citizenDetained(String uuid, long day) {
        Long until = citizenDetentions == null ? null : citizenDetentions.get(uuid);
        return until != null && until >= day;
    }

    public void releaseCitizen(String uuid) {
        if (citizenDetentions != null) citizenDetentions.remove(uuid);
    }

    /** Ends citizen sentences whose last day has passed; returns the released UUIDs. */
    public List<String> expireCitizenDetentions(long day) {
        List<String> released = new ArrayList<>();
        if (citizenDetentions == null) return released;
        citizenDetentions.entrySet().removeIf(entry -> {
            boolean due = entry.getValue() < day;
            if (due) released.add(entry.getKey());
            return due;
        });
        return released;
    }

    public String citizenDetentionSummary() {
        return citizenDetentions == null || citizenDetentions.isEmpty() ? "" : "detained citizens (until day) " + citizenDetentions;
    }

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

    /** A fine with no demand day; it never lapses under fineExpiryDays. */
    public void demandFine(String uuid, int bread) {
        demandFine(uuid, bread, -1);
    }

    public void demandFine(String uuid, int bread, long day) {
        CriminalRecord record = records.get(uuid);
        if (record == null) return;
        if (record.fineOwed == 0) record.fineDay = day;
        record.fineOwed = Math.min(MAX_FINE_OWED, record.fineOwed + bread);
    }

    public void demandRestitution(String uuid, String item, int count) {
        CriminalRecord record = records.get(uuid);
        if (record == null) return;
        if (record.restitution == null) record.restitution = new TreeMap<>();
        record.restitution.merge(item, count, (a, b) -> Math.min(MAX_RESTITUTION_OWED, a + b));
    }

    public Map<String, Integer> restitutionOwed(String uuid) {
        CriminalRecord record = records.get(uuid);
        return record == null || record.restitution == null ? Map.of() : record.restitution;
    }

    public void settleRestitution(String uuid, String item) {
        CriminalRecord record = records.get(uuid);
        if (record == null || record.restitution == null) return;
        record.restitution.remove(item);
        if (record.restitution.isEmpty()) record.restitution = null;
    }

    public void exile(String uuid, long untilDay) {
        CriminalRecord record = records.get(uuid);
        if (record != null) record.exiledUntilDay = Math.max(record.exiledUntilDay, untilDay);
    }

    public boolean exiled(String uuid, long day) {
        CriminalRecord record = records.get(uuid);
        return record != null && record.exiledUntilDay >= day;
    }

    /** Starts or lengthens a detention; an arrest ends because the sentence replaces it. */
    public void detain(String uuid, long untilDay) {
        CriminalRecord record = records.get(uuid);
        if (record == null) return;
        record.detainedUntilDay = Math.max(record.detainedUntilDay, untilDay);
        record.arrested = false;
    }

    public boolean detained(String uuid, long day) {
        CriminalRecord record = records.get(uuid);
        return record != null && record.detainedUntilDay >= day;
    }

    public boolean arrested(String uuid) {
        CriminalRecord record = records.get(uuid);
        return record != null && record.arrested;
    }

    public void arrest(String uuid) {
        CriminalRecord record = records.get(uuid);
        if (record != null) record.arrested = true;
    }

    /** Ends detention and arrest; wanted status, fines and exile are separate. */
    public void release(String uuid) {
        CriminalRecord record = records.get(uuid);
        if (record == null) return;
        record.detainedUntilDay = -1;
        record.arrested = false;
    }

    /** Ends sentences whose last day has passed and fines older than {@code fineExpiryDays} (0 keeps them); returns released names. */
    public List<String> expire(long day, int fineExpiryDays) {
        List<String> released = new ArrayList<>();
        for (CriminalRecord record : records.values()) {
            if (record.detainedUntilDay >= 0 && record.detainedUntilDay < day) {
                record.detainedUntilDay = -1;
                released.add(record.name);
            }
            if (fineExpiryDays > 0 && record.fineOwed > 0 && record.fineDay >= 0 && day - record.fineDay >= fineExpiryDays) {
                record.fineOwed = 0;
                record.fineDay = -1;
            }
        }
        return released;
    }

    /** Players this kingdom has a criminal record for, by UUID. */
    public Map<String, CriminalRecord> all() {
        return java.util.Collections.unmodifiableMap(records);
    }

    /** Creates an empty record so the King can act on a known player who has no offenses yet. */
    public CriminalRecord open(String uuid, String name, long day) {
        CriminalRecord record = records.get(uuid);
        if (record != null) return record;
        if (records.size() >= MAX_RECORDS) evictOldest();
        record = new CriminalRecord();
        record.name = name;
        record.lastDay = day;
        records.put(uuid, record);
        return record;
    }

    public int fineOwed(String uuid) {
        CriminalRecord record = records.get(uuid);
        return record == null ? 0 : record.fineOwed;
    }

    public void settleFine(String uuid) {
        CriminalRecord record = records.get(uuid);
        if (record == null) return;
        record.fineOwed = 0;
        record.fineDay = -1;
    }

    /** Lifts wanted status, fines, restitution, exile, arrest and detention; the offense history stays. */
    public void pardon(String uuid) {
        CriminalRecord record = records.get(uuid);
        if (record == null) return;
        record.wantedUntilDay = -1;
        record.fineOwed = 0;
        record.fineDay = -1;
        record.restitution = null;
        record.exiledUntilDay = -1;
        record.detainedUntilDay = -1;
        record.arrested = false;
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
                if (record.restitution != null) text.append(" restitution owed ").append(record.restitution);
                if (record.exiledUntilDay >= day) text.append(" EXILED until day ").append(record.exiledUntilDay);
                if (record.detainedUntilDay >= day) text.append(" DETAINED until day ").append(record.detainedUntilDay);
                if (record.arrested) text.append(" ARRESTED awaiting surrender");
                text.append(" | ");
            });
        return text.toString();
    }
}
