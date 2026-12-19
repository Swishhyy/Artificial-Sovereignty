package com.swishhyy.artificialsovereignty.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Persistent per-King provider accounting: the current UTC day, a bounded history of past days,
 * a short ring of per-request diagnostics, and the last decision rejection.
 */
public final class ProviderUsage {
    private static final long MILLIS_PER_DAY = 86_400_000L;
    private static final int CHARACTERS_PER_TOKEN = 4;
    public static final int MAX_REJECTION_CHARACTERS = 300;
    public static final int HISTORY_DAYS = 30;
    public static final int RECENT_REQUESTS = 20;

    /** Totals of one finished UTC day. */
    public record DayUsage(long day, int requests, long tokens, int failures, double cost) {
        String describe() {
            return String.format(Locale.ROOT, "day %d: %d requests, %d tokens, %d failed, cost %.4f", day, requests, tokens, failures, cost);
        }
    }

    public long day = -1;
    public int requests;
    public long tokens;
    public int failures;
    public double cost;
    public long exhaustionReportedDay = -1;
    /** Shown to the King in its next observation; cleared once a decision is accepted. */
    public String lastRejection;
    /** Oldest first; null in saves made before usage history existed. */
    public List<DayUsage> history;
    /** Oldest first; null in saves made before request diagnostics existed. */
    public List<RequestRecord> recent;

    public static long utcDay(long epochMillis) {
        return Math.floorDiv(epochMillis, MILLIS_PER_DAY);
    }

    /** Used when a provider does not report usage, so token budgets still bind. */
    public static long estimateTokens(long characters) {
        return (characters + CHARACTERS_PER_TOKEN - 1) / CHARACTERS_PER_TOKEN;
    }

    /** A budget of zero or less is unlimited. */
    public boolean allows(long today, int requestBudget, long tokenBudget) {
        return allows(today, requestBudget, tokenBudget, 0);
    }

    /** A budget of zero or less is unlimited; cost is the administrator-priced estimate. */
    public boolean allows(long today, int requestBudget, long tokenBudget, double costBudget) {
        roll(today);
        return (requestBudget <= 0 || requests < requestBudget) && (tokenBudget <= 0 || tokens < tokenBudget)
            && (costBudget <= 0 || cost < costBudget);
    }

    public void recordRequest(long today) {
        roll(today);
        requests++;
    }

    public void recordTokens(long today, long count) {
        roll(today);
        tokens += Math.max(0, count);
    }

    public void recordCost(long today, double amount) {
        roll(today);
        if (Double.isFinite(amount) && amount > 0) cost += amount;
    }

    public void recordFailure(long today) {
        roll(today);
        failures++;
    }

    public void log(RequestRecord record) {
        if (recent == null) recent = new ArrayList<>();
        recent.add(record);
        while (recent.size() > RECENT_REQUESTS) recent.removeFirst();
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

    public List<DayUsage> history() {
        return history == null ? List.of() : List.copyOf(history);
    }

    public List<RequestRecord> recent() {
        return recent == null ? List.of() : List.copyOf(recent);
    }

    /** Today's totals, then up to {@code days} past days newest first, then up to {@code requestCount} newest requests. */
    public String describe(int days, int requestCount) {
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT, "today (UTC day %d): %d requests, %d tokens, %d failed, estimated cost %.4f",
            day, requests, tokens, failures, cost));
        List<DayUsage> past = history();
        for (int i = past.size() - 1; i >= Math.max(0, past.size() - days); i--) text.append("\n  ").append(past.get(i).describe());
        List<RequestRecord> calls = recent();
        for (int i = calls.size() - 1; i >= Math.max(0, calls.size() - requestCount); i--) text.append("\n  request ").append(calls.get(i).describe());
        return text.toString();
    }

    private void roll(long today) {
        if (day == today) return;
        if (day >= 0 && (requests > 0 || failures > 0 || tokens > 0)) {
            if (history == null) history = new ArrayList<>();
            history.add(new DayUsage(day, requests, tokens, failures, cost));
            while (history.size() > HISTORY_DAYS) history.removeFirst();
        }
        day = today;
        requests = 0;
        tokens = 0;
        failures = 0;
        cost = 0;
    }
}
