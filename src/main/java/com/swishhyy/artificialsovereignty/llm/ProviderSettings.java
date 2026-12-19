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
                               Integer fallbackCooldownSeconds, Map<String, KingPolicy> kings,
                               Integer maxConcurrentRequests, Map<String, Integer> providerConcurrency,
                               Integer maxResponseTokens, Integer maxContextCharacters,
                               Map<String, ModelPrice> pricing, String currency,
                               Integer maxObservationSectionCharacters)
        implements SettingsFile.Validated {
    public static final String FILE_NAME = "providers.json";
    private static final Set<String> PROVIDERS = Set.of("ollama", "openai", "openai_compatible", "anthropic", "gemini", "cli");
    private static final int MAX_KINGS = 256;
    private static final int MAX_CLI_ARGUMENTS = 32;
    private static final int MAX_CONCURRENCY = 16;
    private static final int MIN_RESPONSE_TOKENS = 256, MAX_RESPONSE_TOKENS = 65_536;
    private static final int MIN_CONTEXT_CHARACTERS = 20_000, MAX_CONTEXT_CHARACTERS = 2_000_000;
    private static final int MAX_PRICED_MODELS = 256;
    /** Default total for the optional observation sections; with the compact system prompt this suits a 32k-token local model. */
    public static final int DEFAULT_OBSERVATION_SECTION_CHARACTERS = 12_000;
    private static final int MIN_OBSERVATION_SECTION_CHARACTERS = 2_000, MAX_OBSERVATION_SECTION_CHARACTERS = 1_000_000;
    private static final double MAX_PRICE_PER_MILLION = 10_000;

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

    /**
     * Daily budgets of zero (or a missing cost budget) mean unlimited. Null overrides use the global value;
     * a null structuredOutput uses the provider default (on, except openai_compatible).
     */
    public record KingPolicy(int dailyRequestBudget, long dailyTokenBudget, ProviderReference fallback,
                             Double dailyCostBudget, Integer maxResponseTokens, Integer maxContextCharacters,
                             Boolean structuredOutput) {
        static final KingPolicy UNLIMITED = new KingPolicy(0, 0, null);

        public KingPolicy(int dailyRequestBudget, long dailyTokenBudget, ProviderReference fallback) {
            this(dailyRequestBudget, dailyTokenBudget, fallback, null, null, null, null);
        }

        public double costBudget() { return dailyCostBudget == null ? 0 : dailyCostBudget; }
    }

    /** Administrator-entered price of a model in {@code currency} per million tokens; never fetched. */
    public record ModelPrice(double inputPerMillion, double outputPerMillion) {
        public double cost(long inputTokens, long outputTokens) {
            return (Math.max(0, inputTokens) * inputPerMillion + Math.max(0, outputTokens) * outputPerMillion) / 1_000_000.0;
        }
    }

    /** Per-request transport limits resolved for one King. */
    public record RequestOptions(int maxResponseTokens, int maxContextCharacters, boolean structuredOutput) {}

    public ProviderSettings {
        if (maxRetries == null) maxRetries = 2;
        if (baseBackoffMillis == null) baseBackoffMillis = 1000;
        if (maxBackoffMillis == null) maxBackoffMillis = 30_000;
        if (requestTimeoutSeconds == null) requestTimeoutSeconds = 90;
        if (unhealthyAfterFailures == null) unhealthyAfterFailures = 3;
        if (fallbackCooldownSeconds == null) fallbackCooldownSeconds = 300;
        kings = kings == null ? Map.of() : Map.copyOf(kings);
        if (maxConcurrentRequests == null) maxConcurrentRequests = 2;
        providerConcurrency = providerConcurrency == null ? Map.of() : Map.copyOf(providerConcurrency);
        if (maxResponseTokens == null) maxResponseTokens = 4096;
        if (maxContextCharacters == null) maxContextCharacters = 200_000;
        pricing = pricing == null ? Map.of() : Map.copyOf(pricing);
        if (currency == null) currency = "USD";
        if (maxObservationSectionCharacters == null) maxObservationSectionCharacters = DEFAULT_OBSERVATION_SECTION_CHARACTERS;
    }

    /** The settings shape before the observation section budget existed. */
    public ProviderSettings(Integer maxRetries, Integer baseBackoffMillis, Integer maxBackoffMillis,
                            Integer requestTimeoutSeconds, Integer unhealthyAfterFailures,
                            Integer fallbackCooldownSeconds, Map<String, KingPolicy> kings,
                            Integer maxConcurrentRequests, Map<String, Integer> providerConcurrency,
                            Integer maxResponseTokens, Integer maxContextCharacters,
                            Map<String, ModelPrice> pricing, String currency) {
        this(maxRetries, baseBackoffMillis, maxBackoffMillis, requestTimeoutSeconds, unhealthyAfterFailures,
            fallbackCooldownSeconds, kings, maxConcurrentRequests, providerConcurrency, maxResponseTokens,
            maxContextCharacters, pricing, currency, null);
    }

    /** The settings shape before concurrency, context and pricing options existed. */
    public ProviderSettings(Integer maxRetries, Integer baseBackoffMillis, Integer maxBackoffMillis,
                            Integer requestTimeoutSeconds, Integer unhealthyAfterFailures,
                            Integer fallbackCooldownSeconds, Map<String, KingPolicy> kings) {
        this(maxRetries, baseBackoffMillis, maxBackoffMillis, requestTimeoutSeconds, unhealthyAfterFailures,
            fallbackCooldownSeconds, kings, null, null, null, null, null, null, null);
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
            if (policy.dailyRequestBudget() < 0 || policy.dailyTokenBudget() < 0 || policy.costBudget() < 0
                    || !Double.isFinite(policy.costBudget()))
                throw new IllegalArgumentException("Daily budgets must not be negative");
            if (policy.maxResponseTokens() != null) requireResponseTokens(policy.maxResponseTokens());
            if (policy.maxContextCharacters() != null) requireContext(policy.maxContextCharacters());
            if (policy.fallback() != null) policy.fallback().validate();
        }
        if (maxConcurrentRequests < 1 || maxConcurrentRequests > MAX_CONCURRENCY)
            throw new IllegalArgumentException("maxConcurrentRequests must be 1-" + MAX_CONCURRENCY);
        for (var entry : providerConcurrency.entrySet())
            if (!PROVIDERS.contains(entry.getKey()) || entry.getValue() == null || entry.getValue() < 1 || entry.getValue() > MAX_CONCURRENCY)
                throw new IllegalArgumentException("providerConcurrency needs provider names " + PROVIDERS + " with limits 1-" + MAX_CONCURRENCY);
        requireResponseTokens(maxResponseTokens);
        requireContext(maxContextCharacters);
        if (pricing.size() > MAX_PRICED_MODELS) throw new IllegalArgumentException("Too many priced models");
        for (var entry : pricing.entrySet()) {
            ModelPrice price = entry.getValue();
            if (entry.getKey().isBlank() || entry.getKey().length() > 128 || price == null
                    || !validPrice(price.inputPerMillion()) || !validPrice(price.outputPerMillion()))
                throw new IllegalArgumentException("pricing needs model IDs with inputPerMillion/outputPerMillion 0-" + (int) MAX_PRICE_PER_MILLION);
        }
        if (maxObservationSectionCharacters < MIN_OBSERVATION_SECTION_CHARACTERS || maxObservationSectionCharacters > MAX_OBSERVATION_SECTION_CHARACTERS)
            throw new IllegalArgumentException("maxObservationSectionCharacters must be " + MIN_OBSERVATION_SECTION_CHARACTERS + "-" + MAX_OBSERVATION_SECTION_CHARACTERS);
        if (!currency.matches("[A-Za-z]{1,8}")) throw new IllegalArgumentException("currency must be a short label such as USD");
    }

    private static void requireResponseTokens(int tokens) {
        if (tokens < MIN_RESPONSE_TOKENS || tokens > MAX_RESPONSE_TOKENS)
            throw new IllegalArgumentException("maxResponseTokens must be " + MIN_RESPONSE_TOKENS + "-" + MAX_RESPONSE_TOKENS);
    }

    private static void requireContext(int characters) {
        if (characters < MIN_CONTEXT_CHARACTERS || characters > MAX_CONTEXT_CHARACTERS)
            throw new IllegalArgumentException("maxContextCharacters must be " + MIN_CONTEXT_CHARACTERS + "-" + MAX_CONTEXT_CHARACTERS);
    }

    private static boolean validPrice(double value) {
        return Double.isFinite(value) && value >= 0 && value <= MAX_PRICE_PER_MILLION;
    }

    /** Concurrent requests allowed to one provider endpoint, or the global limit when none is set for that provider. */
    public int concurrencyFor(String provider) {
        return Math.min(maxConcurrentRequests, providerConcurrency.getOrDefault(provider, maxConcurrentRequests));
    }

    public RequestOptions options(ModConfiguration.King king) {
        KingPolicy policy = policy(king.id());
        return new RequestOptions(
            policy.maxResponseTokens() == null ? maxResponseTokens : policy.maxResponseTokens(),
            policy.maxContextCharacters() == null ? maxContextCharacters : policy.maxContextCharacters(),
            policy.structuredOutput() == null ? !king.provider().equals("openai_compatible") : policy.structuredOutput());
    }

    /** Estimated cost of one exchange, or zero when the administrator has not priced the model. */
    public double cost(String model, long inputTokens, long outputTokens) {
        ModelPrice price = pricing.get(model);
        return price == null ? 0 : price.cost(inputTokens, outputTokens);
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
