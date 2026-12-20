package com.swishhyy.artificialsovereignty.diplomacy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A kingdom's foreign relations beyond the treaty book: typed treaty terms, tribute payments,
 * sanctions, accredited ambassadors, contacts, reconnaissance, meetings, violations, attacks between
 * kingdoms and the King's own stance changes. Bounded.
 */
public final class ForeignAffairs {
    public static final int MAX_TERMS = 32;
    public static final int MAX_SANCTIONS = 64;
    public static final int MAX_AMBASSADORS = 8;
    public static final int MAX_LOG = 12;
    public static final int MAX_LOG_LINE = 200;
    public static final int MAX_REPORTS = 16;
    public static final int MAX_CONTACTS = 64;

    public static final int MAX_NOTED = 64;

    /** Treaty key (proposer:id) to its typed terms, held by both parties. */
    public Map<String, TreatyTerms> terms = new LinkedHashMap<>();
    /** "treatyKey|payer" to that obligation's payments, kept by the proposer only (one authoritative ledger). */
    public Map<String, TributeLedger> tribute = new LinkedHashMap<>();
    /** "king:<id>", "player:<name>" or "player:<uuid>" this kingdom refuses to trade or contract with. */
    public List<String> sanctions = new ArrayList<>();
    /** Foreign King id to the UUID of one of our citizens accredited there. */
    public Map<String, String> ambassadors = new LinkedHashMap<>();
    /** Foreign King id to the last day of direct contact (meeting, envoy, correspondence, sighting). */
    public Map<String, Long> contacts = new LinkedHashMap<>();
    /** Foreign King id to the latest reconnaissance report about it. */
    public Map<String, ScoutReport> reconnaissance = new LinkedHashMap<>();
    public List<String> violations = new ArrayList<>();
    public List<String> meetings = new ArrayList<>();
    /** The King's own stance changes with its stated reasons; null in older saves. */
    public List<String> stances = new ArrayList<>();
    /** Attacks between this kingdom's people and another kingdom's, as attributed by the server; null in older saves. */
    public List<String> incidents = new ArrayList<>();
    /** Last game day the daily treaty checks ran for this kingdom. */
    public long checkedDay = -1;
    /** Lasting conditions already reported as violations ("treatyKey|what|party"), so they are reported once. */
    public List<String> noted = new ArrayList<>();

    public static final int RENDERED_LOG = 6;

    /**
     * For the King: typed terms with each obligation's payments (kept by the treaty's proposer, found
     * through {@code affairsOf}), sanctions, ambassadors, contacts, violations and meetings.
     */
    public String render(String self, long day, java.util.function.Function<String, ForeignAffairs> affairsOf) {
        StringBuilder text = new StringBuilder();
        terms.forEach((key, clause) -> {
            text.append(key).append(" ").append(clause.summary());
            String proposer = key.substring(0, key.indexOf(':'));
            ForeignAffairs records = proposer.equals(self) ? this : affairsOf.apply(proposer);
            if (records != null)
                for (var entry : records.tribute.entrySet())
                    if (entry.getKey().startsWith(key + "|"))
                        text.append(" [").append(entry.getKey().substring(key.length() + 1)).append(": ").append(entry.getValue()).append("]");
            text.append("; ");
        });
        if (!sanctions.isEmpty()) text.append("your sanctions: ").append(sanctions).append("; ");
        if (!ambassadors.isEmpty()) text.append("your ambassadors: ").append(ambassadors).append("; ");
        if (!contacts.isEmpty()) {
            text.append("last contact:");
            contacts.forEach((king, last) -> text.append(" ").append(king).append(" ").append(day - last).append("d ago"));
            text.append("; ");
        }
        if (!violations.isEmpty()) text.append("violations: ").append(tail(violations)).append("; ");
        if (!meetings.isEmpty()) text.append("meetings: ").append(tail(meetings)).append("; ");
        if (incidents != null && !incidents.isEmpty()) text.append("attacks between kingdoms: ").append(tail(incidents)).append("; ");
        if (stances != null && !stances.isEmpty()) text.append("your stance changes: ").append(tail(stances)).append("; ");
        return text.toString();
    }

    public String reconnaissance(long day) {
        StringBuilder text = new StringBuilder();
        reconnaissance.forEach((king, report) -> text.append(king).append(": ").append(report.summary(day)).append("; "));
        return text.toString();
    }

    private static List<String> tail(List<String> lines) {
        return lines.subList(Math.max(0, lines.size() - RENDERED_LOG), lines.size());
    }

    public boolean sanctioned(String subject) {
        return sanctions.contains(subject);
    }

    /** Adds subjects not yet sanctioned while room remains; returns how many did not fit. */
    public int adopt(List<String> subjects) {
        int dropped = 0;
        for (String subject : subjects) {
            if (sanctions.contains(subject)) continue;
            if (sanctions.size() >= MAX_SANCTIONS) dropped++;
            else sanctions.add(subject);
        }
        return dropped;
    }

    public boolean sanctionsPlayer(String name, String uuid) {
        return sanctions.contains("player:" + name) || sanctions.contains("player:" + uuid);
    }

    public void contact(String king, long day) {
        if (!contacts.containsKey(king) && contacts.size() >= MAX_CONTACTS)
            contacts.entrySet().stream().min(Map.Entry.comparingByValue()).map(Map.Entry::getKey).ifPresent(contacts::remove);
        contacts.merge(king, day, Math::max);
    }

    public void report(String king, ScoutReport report) {
        if (!reconnaissance.containsKey(king) && reconnaissance.size() >= MAX_REPORTS)
            reconnaissance.entrySet().stream().min(java.util.Comparator.comparingLong(e -> e.getValue().day()))
                .map(Map.Entry::getKey).ifPresent(reconnaissance::remove);
        reconnaissance.put(king, report);
    }

    public void violation(long day, String text) {
        log(violations, day, text);
    }

    public void meeting(long day, String text) {
        log(meetings, day, text);
    }

    public void stance(long day, String text) {
        if (stances == null) stances = new ArrayList<>();
        log(stances, day, text);
    }

    public void incident(long day, String text) {
        if (incidents == null) incidents = new ArrayList<>();
        log(incidents, day, text);
    }

    /** True the first time this condition is noted; later calls return false until it is forgotten. */
    public boolean noteOnce(String condition) {
        if (noted.contains(condition)) return false;
        noted.add(condition);
        while (noted.size() > MAX_NOTED) noted.removeFirst();
        return true;
    }

    /** Drops typed terms, payments and notes of a treaty that ended. */
    public void forget(String treatyKey) {
        terms.remove(treatyKey);
        tribute.keySet().removeIf(key -> key.startsWith(treatyKey + "|"));
        noted.removeIf(condition -> condition.startsWith(treatyKey + "|"));
    }

    public TributeLedger ledger(String treatyKey, String payer) {
        return tribute.computeIfAbsent(treatyKey + "|" + payer, unused -> new TributeLedger());
    }

    private static void log(List<String> lines, long day, String text) {
        String line = "day " + day + ": " + text;
        lines.add(line.length() > MAX_LOG_LINE ? line.substring(0, MAX_LOG_LINE) : line);
        while (lines.size() > MAX_LOG) lines.removeFirst();
    }
}
