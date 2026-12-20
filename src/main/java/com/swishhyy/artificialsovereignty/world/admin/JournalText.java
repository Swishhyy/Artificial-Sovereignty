package com.swishhyy.artificialsovereignty.world.admin;

import java.util.Map;

/** Plain-language journal labels and short summaries for the admin panel. Minecraft-free. */
public final class JournalText {
    /** Longest summary shown in the list; the full text opens on click. */
    public static final int BRIEF_CHARS = 140;

    private static final Map<String, String> LABELS = Map.ofEntries(
        Map.entry("decision", "Decided"),
        Map.entry("decision_rejected", "Rejected"),
        Map.entry("decision_correction", "Asked to fix"),
        Map.entry("decision_note", "Adjusted"),
        Map.entry("stuck", "Stuck"),
        Map.entry("job_stalled", "Job stalled"),
        Map.entry("decision_rolled_back", "Undone"),
        Map.entry("llm_error", "Model error"),
        Map.entry("spawn", "Arrived"),
        Map.entry("scouting", "Scouting"),
        Map.entry("founding", "Founded claim"),
        Map.entry("settle_failed", "Site refused"),
        Map.entry("recruitment", "Recruited"),
        Map.entry("recruitment_status", "Recruiting"),
        Map.entry("template", "New job"),
        Map.entry("action_failure", "Job step failed"),
        Map.entry("behavior_finished", "Job finished"),
        Map.entry("king_message", "King said"),
        Map.entry("diplomacy_undelivered", "Letter waiting"),
        Map.entry("stance", "Stance changed"),
        Map.entry("observation", "Observed"),
        Map.entry("provider_budget_exhausted", "Budget used up"));

    private JournalText() {}

    public static String label(String category) {
        if (category == null || category.isEmpty()) return "Event";
        String known = LABELS.get(category);
        if (known != null) return known;
        String words = category.replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /** The summary without the long allowed-value lists and examples meant for the King. */
    public static String brief(String summary) {
        if (summary == null) return "";
        String text = summary;
        for (String tail : new String[] {"; allowed:", "; e.g.", "; use only", "; remove it or use one of"}) {
            int cut = text.indexOf(tail);
            if (cut > 0) text = text.substring(0, cut);
        }
        int quoted = text.indexOf(", got {");
        if (quoted > 0) text = text.substring(0, quoted) + " (got an object)";
        return text.length() <= BRIEF_CHARS ? text : text.substring(0, BRIEF_CHARS - 3) + "...";
    }
}
