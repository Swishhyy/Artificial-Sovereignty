package com.swishhyy.artificialsovereignty.diplomacy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A kingdom's foreign relations beyond the treaty book: typed treaty terms, tribute payments,
 * sanctions, accredited ambassadors, contacts, reconnaissance, meetings and violations. Bounded.
 */
public final class ForeignAffairs {
    public static final int MAX_TERMS = 32;
    public static final int MAX_SANCTIONS = 64;
    public static final int MAX_AMBASSADORS = 8;
    public static final int MAX_LOG = 12;
    public static final int MAX_LOG_LINE = 200;
    public static final int MAX_REPORTS = 16;
    public static final int MAX_CONTACTS = 64;

    /** Treaty key (proposer:id) to its typed terms, held by both parties. */
    public Map<String, TreatyTerms> terms = new LinkedHashMap<>();
    /** "treatyKey|payer" to that obligation's payments, held by both parties. */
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
    /** Last game day the daily treaty checks ran for this kingdom. */
    public long checkedDay = -1;

    public boolean sanctioned(String subject) {
        return sanctions.contains(subject);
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

    public TributeLedger ledger(String treatyKey, String payer) {
        return tribute.computeIfAbsent(treatyKey + "|" + payer, unused -> new TributeLedger());
    }

    private static void log(List<String> lines, long day, String text) {
        String line = "day " + day + ": " + text;
        lines.add(line.length() > MAX_LOG_LINE ? line.substring(0, MAX_LOG_LINE) : line);
        while (lines.size() > MAX_LOG) lines.removeFirst();
    }
}
