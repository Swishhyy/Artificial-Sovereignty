package com.swishhyy.artificialsovereignty.chat;

import java.util.Locale;
import java.util.Set;

/**
 * How a kingdom message or journal event should stand out, shared by server chat lines and the
 * panel console so both use the same colors. Colors are opaque ARGB.
 */
public enum MessageTone {
    /** Rejections, failures and deaths. */
    ERROR(0xFFFF5555),
    /** Shortages, exhausted budgets, war and quarantined templates. */
    WARNING(0xFFFFAA00),
    /** What a King or citizen said: speech, proclamations, diplomacy. */
    SPEECH(0xFF55FFFF),
    /** Notable and critical events without a more specific tone. */
    NOTABLE(0xFFFFFF55),
    /** Operational noise. */
    ROUTINE(0xFFAAAAAA);

    private static final Set<String> ERROR_WORDS = Set.of("error", "rejected", "failed", "failure", "death", "starvation");
    private static final Set<String> WARNING_WORDS = Set.of("exhausted", "shortage", "emergency", "quarantined", "skipped", "correction",
        "war", "siege", "unassigned");
    private static final Set<String> SPEECH_CATEGORIES = Set.of("king_message", "proclamation", "diplomacy");
    private static final Set<String> NOTABLE_IMPORTANCE = Set.of("notable", "critical");

    private final int argb;

    MessageTone(int argb) { this.argb = argb; }

    public int argb() { return argb; }

    /** RGB without alpha, as chat text colors take it. */
    public int rgb() { return argb & 0xFFFFFF; }

    /**
     * Tone of a journal event from its category (for example {@code decision_rejected}) and its
     * importance name; unknown or blank values fall back to the importance, then to routine.
     */
    public static MessageTone of(String category, String importance) {
        String name = category == null ? "" : category.toLowerCase(Locale.ROOT);
        if (SPEECH_CATEGORIES.contains(name)) return SPEECH;
        for (String word : name.split("_", -1)) {
            if (ERROR_WORDS.contains(word)) return ERROR;
        }
        if (name.contains("rolled_back")) return ERROR;
        for (String word : name.split("_", -1)) {
            if (WARNING_WORDS.contains(word)) return WARNING;
        }
        return importance != null && NOTABLE_IMPORTANCE.contains(importance.toLowerCase(Locale.ROOT)) ? NOTABLE : ROUTINE;
    }
}
