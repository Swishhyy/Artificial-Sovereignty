package com.swishhyy.artificialsovereignty.llm;

/** Persistent per-King provider accounting for the current UTC day, plus the last decision rejection. */
public final class ProviderUsage {
    private static final long MILLIS_PER_DAY = 86_400_000L;
    private static final int CHARACTERS_PER_TOKEN = 4;
    public static final int MAX_REJECTION_CHARACTERS = 300;

    public long day = -1;
    public int requests;
    public long tokens;
    public long exhaustionReportedDay = -1;
    /** Shown to the King in its next observation; cleared once a decision is accepted. */
    public String lastRejection;

    public static long utcDay(long epochMillis) {
        return Math.floorDiv(epochMillis, MILLIS_PER_DAY);
    }

    /** Used when a provider does not report usage, so token budgets still bind. */
    public static long estimateTokens(long characters) {
        return (characters + CHARACTERS_PER_TOKEN - 1) / CHARACTERS_PER_TOKEN;
    }

    /** A budget of zero or less is unlimited. */
    public boolean allows(long today, int requestBudget, long tokenBudget) {
        roll(today);
        return (requestBudget <= 0 || requests < requestBudget) && (tokenBudget <= 0 || tokens < tokenBudget);
    }

    public void recordRequest(long today) {
        roll(today);
        requests++;
    }

    public void recordTokens(long today, long count) {
        roll(today);
        tokens += Math.max(0, count);
    }

    /** True only the first time it is called on a given day, so exhaustion is reported once. */
    public boolean claimExhaustionNotice(long today) {
        if (exhaustionReportedDay == today) return false;
        exhaustionReportedDay = today;
        return true;
    }

    public void recordRejection(String reason) {
        lastRejection = reason == null ? null
            : reason.length() > MAX_REJECTION_CHARACTERS ? reason.substring(0, MAX_REJECTION_CHARACTERS) : reason;
    }

    private void roll(long today) {
        if (day == today) return;
        day = today;
        requests = 0;
        tokens = 0;
    }
}
