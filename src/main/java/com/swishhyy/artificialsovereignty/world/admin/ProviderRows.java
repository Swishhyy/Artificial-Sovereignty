package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderUsage;
import com.swishhyy.artificialsovereignty.network.AdminView.Row;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Providers page: one row per King with its route, health, budgets and today's usage. Credentials
 * never leave the server: a key is reported only as whether its environment variable holds a value,
 * never the variable's name, and CLI arguments are never sent.
 */
final class ProviderRows {
    static final String KEY_SET = "key variable set";
    static final String NO_KEY = "none configured";
    private static final String UNLIMITED = "unlimited";

    private ProviderRows() {}

    static List<Row> rows(List<ModConfiguration.King> kings, AdminWorld world) {
        ProviderSettings settings = world.providerSettings();
        List<Row> rows = new ArrayList<>();
        rows.add(AdminSnapshotBuilder.row("defaults", "Retry and health rules", retries(settings), Map.of()));
        for (var king : kings) rows.add(king(king, settings, world));
        return rows;
    }

    private static Map<String, String> retries(ProviderSettings settings) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("retries", settings.maxRetries() + ", backoff " + settings.baseBackoffMillis() + "-" + settings.maxBackoffMillis() + " ms");
        fields.put("request timeout", settings.requestTimeoutSeconds() + " s");
        fields.put("fallback after", settings.unhealthyAfterFailures() + " failures, for " + settings.fallbackCooldownSeconds() + " s");
        return fields;
    }

    private static Row king(ModConfiguration.King king, ProviderSettings settings, AdminWorld world) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("enabled", Boolean.toString(king.enabled()));
        fields.put("primary", route(king.provider(), king.model(), king.endpoint()));
        fields.put(KEY_SET, keyStatus(king.provider(), king.apiKeyEnvironmentVariable(), world));
        var policy = settings.policy(king.id());
        var fallback = policy.fallback();
        fields.put("fallback", fallback == null ? "none" : route(fallback.provider(), fallback.model(), fallback.endpoint())
            + ", key " + keyStatus(fallback.provider(), fallback.apiKeyEnvironmentVariable(), world));
        fields.put("health", world.providerHealth(king));
        fields.put("daily budget", budget(policy.dailyRequestBudget(), "requests") + ", " + budget(policy.dailyTokenBudget(), "tokens"));
        KingdomState state = world.kingdoms().get(king.id());
        if (state != null) {
            ProviderUsage usage = state.providerUsage;
            boolean today = usage != null && usage.day == world.providerDay();
            fields.put("used today", (today ? usage.requests : 0) + " requests, " + (today ? usage.tokens : 0) + " tokens");
            fields.put("lifetime", state.requests + " requests (" + state.failedRequests + " failed), reported tokens in/out "
                + state.inputTokens + "/" + state.outputTokens);
            if (usage != null && usage.lastRejection != null) fields.put("last rejected decision", usage.lastRejection);
        }
        fields.put("cost", "not tracked: the mod has no price table; use token counts with your provider's pricing");
        return AdminSnapshotBuilder.row(king.id(), "King " + king.id(), fields, Map.of());
    }

    /** "cli (administrator command)" for CLI routes, whose argv is never shown; otherwise provider/model at the redacted endpoint. */
    static String route(String provider, String model, String endpoint) {
        if ("cli".equals(provider)) return "cli/" + model + " (administrator-configured command)";
        String shown = AdminText.redactEndpoint(endpoint);
        return provider + "/" + model + (shown.isEmpty() ? "" : " at " + shown);
    }

    /** Whether the configured key variable holds a value; the variable's name is never revealed. */
    static String keyStatus(String provider, String variable, AdminWorld world) {
        if ("cli".equals(provider) || variable == null || variable.isBlank()) return NO_KEY;
        return world.environmentVariableSet(variable) ? "yes" : "no (the server cannot authenticate)";
    }

    private static String budget(long limit, String unit) {
        return limit <= 0 ? UNLIMITED + " " + unit : limit + " " + unit;
    }
}
