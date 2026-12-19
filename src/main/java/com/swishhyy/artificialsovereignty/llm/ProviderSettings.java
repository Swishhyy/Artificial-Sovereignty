package com.swishhyy.artificialsovereignty.llm;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Administrator-owned provider reliability settings (config/artificial-sovereignty/providers.json).
 * Fallbacks name an environment variable for their key, never the key itself.
 */
public record ProviderSettings(Integer maxRetries, Integer baseBackoffMillis, Integer maxBackoffMillis,
                               Integer requestTimeoutSeconds, Integer unhealthyAfterFailures,
                               Integer fallbackCooldownSeconds, Map<String, KingPolicy> kings)
        implements SettingsFile.Validated {
    public static final String FILE_NAME = "providers.json";
    private static final Set<String> PROVIDERS = Set.of("ollama", "openai", "openai_compatible", "anthropic", "gemini", "cli");
    private static final int MAX_KINGS = 256;
    private static final int MAX_CLI_ARGUMENTS = 32;

    /** Another provider used while the primary is unhealthy. A CLI fallback needs an explicit argv. */
    public record ProviderReference(String provider, String model, String endpoint, String apiKeyEnvironmentVariable,
                                    List<String> cliCommand) {
        public ProviderReference { if (cliCommand == null) cliCommand = List.of(); }

        void validate() {
            if (provider == null || !PROVIDERS.contains(provider)) throw new IllegalArgumentException("Unsupported fallback provider");
            if (model == null || model.isBlank() || model.length() > 128) throw new IllegalArgumentException("Invalid fallback model");
            if (apiKeyEnvironmentVariable != null && !apiKeyEnvironmentVariable.isEmpty()
                    && !apiKeyEnvironmentVariable.matches("[A-Za-z_][A-Za-z0-9_]{0,127}"))
                throw new IllegalArgumentException("apiKeyEnvironmentVariable must be an environment variable name, not a key");
            if (provider.equals("cli")) {
                if (cliCommand.isEmpty() || cliCommand.size() > MAX_CLI_ARGUMENTS || cliCommand.stream().anyMatch(a -> a == null || a.isEmpty()))
                    throw new IllegalArgumentException("A CLI fallback needs an administrator-configured cliCommand");
                return;
            }
            URI uri;
            try { uri = URI.create(endpoint); }
            catch (RuntimeException exception) { throw new IllegalArgumentException("Invalid fallback endpoint"); }
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getUserInfo() != null
                    || uri.getQuery() != null || endpoint.length() > 256)
                throw new IllegalArgumentException("Fallback endpoint must be a plain HTTP(S) URL without credentials");
        }
    }

    /** Daily budgets of zero mean unlimited. */
    public record KingPolicy(int dailyRequestBudget, long dailyTokenBudget, ProviderReference fallback) {
        static final KingPolicy UNLIMITED = new KingPolicy(0, 0, null);
    }

    public ProviderSettings {
        if (maxRetries == null) maxRetries = 2;
        if (baseBackoffMillis == null) baseBackoffMillis = 1000;
        if (maxBackoffMillis == null) maxBackoffMillis = 30_000;
        if (requestTimeoutSeconds == null) requestTimeoutSeconds = 90;
        if (unhealthyAfterFailures == null) unhealthyAfterFailures = 3;
        if (fallbackCooldownSeconds == null) fallbackCooldownSeconds = 300;
        kings = kings == null ? Map.of() : Map.copyOf(kings);
    }

    public static ProviderSettings defaults() {
        return new ProviderSettings(null, null, null, null, null, null, null);
    }

    public static ProviderSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, ProviderSettings.class, ProviderSettings::defaults);
    }

    @Override
    public void validate() {
        if (maxRetries < 0 || maxRetries > 5) throw new IllegalArgumentException("maxRetries must be 0-5");
        if (baseBackoffMillis < 100 || baseBackoffMillis > 60_000) throw new IllegalArgumentException("baseBackoffMillis must be 100-60000");
        if (maxBackoffMillis < baseBackoffMillis || maxBackoffMillis > 300_000)
            throw new IllegalArgumentException("maxBackoffMillis must be between baseBackoffMillis and 300000");
        if (requestTimeoutSeconds < 5 || requestTimeoutSeconds > 300) throw new IllegalArgumentException("requestTimeoutSeconds must be 5-300");
        if (unhealthyAfterFailures < 1 || unhealthyAfterFailures > 100) throw new IllegalArgumentException("unhealthyAfterFailures must be 1-100");
        if (fallbackCooldownSeconds < 10 || fallbackCooldownSeconds > 86_400) throw new IllegalArgumentException("fallbackCooldownSeconds must be 10-86400");
        if (kings.size() > MAX_KINGS) throw new IllegalArgumentException("Too many King provider policies");
        for (var entry : kings.entrySet()) {
            KingPolicy policy = entry.getValue();
            if (entry.getKey().isBlank() || entry.getKey().length() > 64 || policy == null)
                throw new IllegalArgumentException("Invalid King provider policy");
            if (policy.dailyRequestBudget() < 0 || policy.dailyTokenBudget() < 0)
                throw new IllegalArgumentException("Daily budgets must not be negative");
            if (policy.fallback() != null) policy.fallback().validate();
        }
    }

    public RetryPolicy retryPolicy() {
        return new RetryPolicy(maxRetries, baseBackoffMillis, maxBackoffMillis);
    }

    public KingPolicy policy(String kingId) {
        return kings.getOrDefault(kingId, KingPolicy.UNLIMITED);
    }

    /** The primary King settings with the fallback provider swapped in, or null when none is configured. */
    public ModConfiguration.King fallbackFor(ModConfiguration.King primary) {
        ProviderReference fallback = policy(primary.id()).fallback();
        if (fallback == null) return null;
        return new ModConfiguration.King(primary.id(), primary.enabled(), fallback.provider(), fallback.model(),
            fallback.provider().equals("cli") ? "" : fallback.endpoint(), fallback.apiKeyEnvironmentVariable(),
            fallback.cliCommand(), primary.startingVillagers(), primary.startingBread(), primary.deathPolicy(),
            primary.startingItems(), primary.starterBeds());
    }
}
