package com.swishhyy.artificialsovereignty.governance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Revision number, dates, optional expiry and a bounded history of earlier wordings of one law. */
public final class LawRecord {
    public static final int MAX_HISTORY = 4;
    static final int HISTORY_TEXT = 120;

    public int revision;
    public long enactedDay;
    public long revisedDay;
    /** Day the law lapses; -1 never. */
    public long expiresDay = -1;
    /** Day it was repealed or lapsed; -1 while in force. */
    public long repealedDay = -1;
    public List<String> history = new ArrayList<>();

    void revise(String previousText, boolean repeal, long day) {
        if (previousText != null) {
            if (history.size() >= MAX_HISTORY) history.removeFirst();
            history.add("r" + revision + " d" + revisedDay + ": "
                + previousText.substring(0, Math.min(HISTORY_TEXT, previousText.length())));
        }
        if (repeal) {
            repealedDay = day;
            expiresDay = -1;
            return;
        }
        if (revision == 0 || repealedDay >= 0) enactedDay = day;
        repealedDay = -1;
        revision++;
        revisedDay = day;
    }

    boolean expired(long day) {
        return expiresDay >= 0 && day >= expiresDay;
    }

    static void evictOldestRepealed(Map<String, LawRecord> records) {
        records.entrySet().stream().filter(entry -> entry.getValue().repealedDay >= 0)
            .min(Comparator.comparingLong(entry -> entry.getValue().repealedDay))
            .map(Map.Entry::getKey).ifPresent(records::remove);
    }

    @Override public String toString() {
        return "r" + revision + " enacted d" + enactedDay + (revisedDay != enactedDay ? " revised d" + revisedDay : "")
            + (expiresDay >= 0 ? " expires d" + expiresDay : "") + (repealedDay >= 0 ? " repealed d" + repealedDay : "")
            + (history.isEmpty() ? "" : " earlier " + history);
    }
}
