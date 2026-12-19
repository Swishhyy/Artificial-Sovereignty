package com.swishhyy.artificialsovereignty.world.housing;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Deterministic citizen work rate from fatigue, proficiency and morale; both features are off by
 * default, which leaves the step budget unchanged. Minecraft-free.
 */
public final class WorkRate {
    /** A citizen at zero morale still works at half pace. */
    static final int MIN_MORALE_PERCENT_OF_PACE = 50;
    static final int MAX_TRACKED_TEMPLATES = 16;
    static final int MAX_EXPERIENCE = 1_000_000;

    private WorkRate() {}

    public static boolean fatigued(HousingSettings settings, long daysAwake) {
        return settings.fatigueDays() > 0 && daysAwake >= settings.fatigueDays();
    }

    /** Proficiency percent (100 = untrained) from successful actions in the current template. */
    public static int proficiencyPercent(HousingSettings settings, int experience) {
        if (!settings.characteristics()) return 100;
        return (int) Math.min(settings.maxProficiencyPercent(), 100L + Math.max(0, experience) / settings.actionsPerProficiencyPercent());
    }

    /** Morale 0-100, lowered by unpaid upkeep days and homelessness. */
    public static int morale(HousingSettings settings, int hungerDays, boolean homeless) {
        if (!settings.characteristics()) return 100;
        int morale = 100 - Math.max(0, hungerDays) * settings.hungerMoralePenalty() - (homeless ? settings.homelessMoralePenalty() : 0);
        return Math.max(0, Math.min(100, morale));
    }

    /**
     * Behavior steps for one citizen tick: the base budget scaled by fatigue, proficiency and morale,
     * at least 1 and never above the administrator's per-tick maximum.
     */
    public static int steps(HousingSettings settings, int baseSteps, int maxSteps, long daysAwake,
                            int experience, int hungerDays, boolean homeless) {
        double pace = (fatigued(settings, daysAwake) ? settings.fatiguedStepPercent() / 100.0 : 1.0)
            * proficiencyPercent(settings, experience) / 100.0
            * (MIN_MORALE_PERCENT_OF_PACE + (100 - MIN_MORALE_PERCENT_OF_PACE) * morale(settings, hungerDays, homeless) / 100.0) / 100.0;
        return (int) Math.max(1, Math.min(maxSteps, Math.round(baseSteps * pace)));
    }

    /**
     * Adds one successful action in {@code template} and returns the (possibly new) map. At most
     * {@link #MAX_TRACKED_TEMPLATES} templates are kept; a new one replaces the least practised.
     */
    public static Map<String, Integer> gain(Map<String, Integer> experience, String template) {
        Map<String, Integer> result = experience == null ? new LinkedHashMap<>() : experience;
        if (!result.containsKey(template) && result.size() >= MAX_TRACKED_TEMPLATES)
            result.entrySet().stream().min(Map.Entry.comparingByValue(Comparator.naturalOrder()))
                .map(Map.Entry::getKey).ifPresent(result::remove);
        result.merge(template, 1, (old, one) -> Math.min(MAX_EXPERIENCE, old + one));
        return result;
    }
}
