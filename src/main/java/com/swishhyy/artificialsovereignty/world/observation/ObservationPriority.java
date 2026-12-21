package com.swishhyy.artificialsovereignty.world.observation;

import com.swishhyy.artificialsovereignty.world.observation.ObservationBudget.Priority;
import java.util.HashMap;
import java.util.Map;

/**
 * Which observation sections survive a tight budget. Kept apart from the section list so a new
 * section needs no priority (it is NORMAL) and only deliberate choices are listed here.
 */
public final class ObservationPriority {
    private static final Map<String, Priority> PRIORITIES = new HashMap<>();

    static {
        set(Priority.ESSENTIAL, "realm vitals", "standing decree", "server rules", "your last rejected decision", "your plan", "jobs", "threats", "alarm", "injured", "food");
        set(Priority.HIGH, "lessons learned", "defend on sight", "tasks and departments", "housing", "citizen condition", "storage", "construction", "military",
            "relevant knowledge", "recalled events", "foreign affairs", "civic affairs", "player petitions and agreements", "justice", "treaties");
        set(Priority.LOW, "known facts", "ender eye bearings", "citizen names", "portals", "reconnaissance",
            "reputation", "your identity", "offline work (estimates are not goods)", "settlement plan", "blueprint materials",
            "tools in hand", "equipment", "farm production", "livestock", "citizens abroad",
            "starter library (optional; adopt by name)");
    }

    private ObservationPriority() {}

    private static void set(Priority priority, String... labels) {
        for (String label : labels) PRIORITIES.put(label, priority);
    }

    /** Every label given a priority here, so a test can catch one that no longer names a section. */
    public static java.util.Set<String> labels() {
        return java.util.Collections.unmodifiableSet(PRIORITIES.keySet());
    }

    public static Priority of(String label) {
        return PRIORITIES.getOrDefault(label, Priority.NORMAL);
    }
}
