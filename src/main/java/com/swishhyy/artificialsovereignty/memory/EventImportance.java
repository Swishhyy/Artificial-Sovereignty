package com.swishhyy.artificialsovereignty.memory;

import java.util.Set;

/** How long an event deserves to be remembered. Ordered from least to most important. */
public enum EventImportance {
    /** Frequent operational noise; only counted. */
    ROUTINE,
    /** Worth keeping in long-term memory. Unknown categories land here so new features stay visible. */
    NOTABLE,
    /** Turning points of the kingdom; evicted from long-term memory last. */
    CRITICAL;

    private static final Set<String> CRITICAL_CATEGORIES = Set.of(
        "king_death", "succession", "starvation", "state_recovered", "treaty_broken");
    private static final String WAR = "war";
    private static final String WAR_PREFIX = "war_";
    private static final Set<String> ROUTINE_CATEGORIES = Set.of(
        "observation", "action_failure", "behavior_notice", "behavior_finished", "behavior_stopped",
        "decision", "decision_correction", "damage", "territory_activity", "visitor", "shortage",
        "tax", "donation", "llm_error", "template", "assignment_skipped", "king_message");

    public static EventImportance of(String category) {
        if (category == null) return NOTABLE;
        if (CRITICAL_CATEGORIES.contains(category) || category.equals(WAR) || category.startsWith(WAR_PREFIX)) return CRITICAL;
        return ROUTINE_CATEGORIES.contains(category) ? ROUTINE : NOTABLE;
    }
}
