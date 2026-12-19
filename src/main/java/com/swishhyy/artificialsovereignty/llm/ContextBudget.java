package com.swishhyy.artificialsovereignty.llm;

/**
 * Fits a strategic request into a King's context budget. The system prompt is the capability
 * reference and is never cut; an oversized observation loses its middle, keeping the identity and
 * inventory at the start and the trigger at the end, with a marker saying how much was omitted.
 */
public final class ContextBudget {
    /** Smallest observation worth sending; below this the budget is unusable. */
    static final int MIN_OBSERVATION_CHARACTERS = 2_000;
    private static final double HEAD_SHARE = 2.0 / 3.0;

    public record Fitted(String user, int omittedCharacters) {}

    private ContextBudget() {}

    public static Fitted fit(String system, String user, int maxCharacters) {
        if (system.length() + user.length() <= maxCharacters) return new Fitted(user, 0);
        int room = maxCharacters - system.length();
        if (room < MIN_OBSERVATION_CHARACTERS)
            throw new IllegalArgumentException("The system prompt leaves no room in maxContextCharacters " + maxCharacters + "; raise it in providers.json");
        // The marker takes room too; sized for the largest possible count so the result never exceeds the budget.
        int omitted = user.length() - room + marker(user.length()).length();
        String marker = marker(omitted);
        int keep = user.length() - omitted;
        int head = (int) (keep * HEAD_SHARE);
        return new Fitted(user.substring(0, head) + marker + user.substring(user.length() - (keep - head)), omitted);
    }

    private static String marker(int omitted) {
        return " [... " + omitted + " observation characters omitted to fit the context budget ...] ";
    }
}
