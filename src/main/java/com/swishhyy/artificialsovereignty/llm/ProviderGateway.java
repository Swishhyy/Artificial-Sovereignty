package com.swishhyy.artificialsovereignty.llm;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;

/**
 * Routes a King's strategic request to its primary or fallback provider, retries transient
 * failures with backoff, and tracks per-route health. Holds no Minecraft state.
 */
public final class ProviderGateway {
    /** Sends exactly one request; {@link InferenceClient#request} in production, a mock in tests. */
    @FunctionalInterface
    public interface Transport {
        CompletableFuture<InferenceClient.Result> send(ModConfiguration.King king, String system, String user, Duration timeout);
    }

    /** The answer, which provider settings produced it, and how many observation characters were trimmed to fit. */
    public record Outcome(InferenceClient.Result result, boolean usedFallback, ModConfiguration.King target, int omittedCharacters) {}

    /** Model discovery for administrators; {@link InferenceClient#listModels} in production. */
    @FunctionalInterface
    public interface ModelSource {
        CompletableFuture<List<String>> list(ModConfiguration.King king, Duration timeout);
    }

    /** Thrown when the provider endpoint already carries its configured number of requests. */
    public static final class ProviderBusyException extends IllegalStateException {
        ProviderBusyException(String key) { super("Provider endpoint at its concurrency limit: " + key.substring(0, key.indexOf('@'))); }
    }

    private static final String PRIMARY = "primary";
    private static final int HEALTH_REPORT_MODELS = 12;
    private static final String FALLBACK = "fallback";

    private final Transport transport;
    private final LongFunction<Executor> delays;
    private final LongSupplier clock;
    private final DoubleSupplier jitter;
    private final Map<String, ProviderHealth> health = new ConcurrentHashMap<>();
    private final ProviderConcurrency concurrency = new ProviderConcurrency();
    private final Map<String, List<String>> discoveredModels = new ConcurrentHashMap<>();
    private ModelSource modelSource = (king, timeout) -> CompletableFuture.failedFuture(
        new IllegalArgumentException("Model discovery is not available"));
    private volatile ProviderSettings settings;

    public ProviderGateway(ProviderSettings settings, Transport transport, LongFunction<Executor> delays,
                           LongSupplier clock, DoubleSupplier jitter) {
        this.settings = settings;
        this.transport = transport;
        this.delays = delays;
        this.clock = clock;
        this.jitter = jitter;
    }

    public static ProviderGateway create(ProviderSettings settings) {
        InferenceClient client = new InferenceClient();
        AtomicReference<ProviderGateway> self = new AtomicReference<>();
        ProviderGateway gateway = new ProviderGateway(settings,
            (king, system, user, timeout) -> client.request(king, system, user, timeout, self.get().settings().options(king)),
            millis -> CompletableFuture.delayedExecutor(millis, TimeUnit.MILLISECONDS, InferenceClient.BLOCKING_IO),
            System::currentTimeMillis, () -> ThreadLocalRandom.current().nextDouble());
        self.set(gateway);
        gateway.modelSource = client::listModels;
        return gateway;
    }

    /** Replaces model discovery; for tests. */
    public void useModelSource(ModelSource source) { modelSource = source; }

    public ProviderSettings settings() { return settings; }

    public void configure(ProviderSettings updated) { settings = updated; }

    /**
     * Sends one strategic request, trimming the observation to the King's context budget. Holds one of the
     * target endpoint's concurrency slots until every retry has finished; check {@link #hasCapacity} first.
     */
    public CompletableFuture<Outcome> request(ModConfiguration.King primary, String system, String user) {
        ProviderSettings current = settings;
        boolean useFallback = fallbackActive(current, primary);
        ModConfiguration.King target = useFallback ? current.fallbackFor(primary) : primary;
        ContextBudget.Fitted fitted;
        try {
            fitted = ContextBudget.fit(system, user, current.options(target).maxContextCharacters());
        } catch (IllegalArgumentException tooLarge) {
            return CompletableFuture.failedFuture(tooLarge);
        }
        String key = ProviderConcurrency.key(target);
        if (!concurrency.tryAcquire(key, current.concurrencyFor(target.provider())))
            return CompletableFuture.failedFuture(new ProviderBusyException(key));
        return attempt(current.retryPolicy(), timeout(current), target,
                route(primary.id(), useFallback ? FALLBACK : PRIMARY), system, fitted.user(), 0)
            .whenComplete((ignored, failure) -> concurrency.release(key))
            .thenApply(result -> new Outcome(result, useFallback, target, fitted.omittedCharacters()));
    }

    /** The provider settings a request for this King would use now: the fallback while the primary is unhealthy. */
    public ModConfiguration.King target(ModConfiguration.King primary) {
        ProviderSettings current = settings;
        return fallbackActive(current, primary) ? current.fallbackFor(primary) : primary;
    }

    /** Whether the endpoint a request for this King would use has a free concurrency slot. */
    public boolean hasCapacity(ModConfiguration.King primary) {
        ModConfiguration.King target = target(primary);
        return concurrency.hasCapacity(ProviderConcurrency.key(target), settings.concurrencyFor(target.provider()));
    }

    /** Asks the primary endpoint for its models and remembers the answer for the panel and health report. */
    public CompletableFuture<List<String>> discoverModels(ModConfiguration.King primary) {
        return modelSource.list(primary, timeout(settings)).thenApply(models -> {
            discoveredModels.put(primary.id(), models);
            return models;
        });
    }

    public List<String> discoveredModels(String kingId) {
        return discoveredModels.getOrDefault(kingId, List.of());
    }

    /** One request to the primary provider without retries, for operator diagnostics. */
    public CompletableFuture<InferenceClient.Result> probe(ModConfiguration.King primary, String system, String user) {
        return attempt(new RetryPolicy(0, 0, 0), timeout(settings), primary, route(primary.id(), PRIMARY), system, user, 0);
    }

    public String healthReport(ModConfiguration.King primary) {
        ProviderSettings current = settings;
        StringBuilder report = new StringBuilder("primary ").append(primary.provider()).append('/').append(primary.model())
            .append(": ").append(route(primary.id(), PRIMARY).describe());
        String key = ProviderConcurrency.key(primary);
        report.append("\nin flight to this endpoint: ").append(concurrency.active(key)).append('/').append(current.concurrencyFor(primary.provider()));
        List<String> models = discoveredModels(primary.id());
        if (!models.isEmpty()) report.append("\ndiscovered models (").append(models.size()).append("): ")
            .append(String.join(", ", models.subList(0, Math.min(models.size(), HEALTH_REPORT_MODELS))))
            .append(models.size() > HEALTH_REPORT_MODELS ? ", ..." : "");
        ModConfiguration.King fallback = current.fallbackFor(primary);
        if (fallback == null) return report.append("\nno fallback configured").toString();
        return report.append("\nfallback ").append(fallback.provider()).append('/').append(fallback.model()).append(": ")
            .append(route(primary.id(), FALLBACK).describe())
            .append("\nactive route: ").append(fallbackActive(current, primary) ? FALLBACK : PRIMARY).toString();
    }

    private boolean fallbackActive(ProviderSettings current, ModConfiguration.King primary) {
        return current.fallbackFor(primary) != null && route(primary.id(), PRIMARY).isUnhealthy(clock.getAsLong(),
            current.unhealthyAfterFailures(), current.fallbackCooldownSeconds() * 1000L);
    }

    private ProviderHealth route(String kingId, String route) {
        return health.computeIfAbsent(kingId + "/" + route, ignored -> new ProviderHealth());
    }

    private static Duration timeout(ProviderSettings current) {
        return Duration.ofSeconds(current.requestTimeoutSeconds());
    }

    private CompletableFuture<InferenceClient.Result> attempt(RetryPolicy policy, Duration timeout, ModConfiguration.King king,
                                                              ProviderHealth routeHealth, String system, String user, int retry) {
        long started = clock.getAsLong();
        CompletableFuture<InferenceClient.Result> sent;
        try {
            sent = transport.send(king, system, user, timeout);
        } catch (RuntimeException exception) {
            sent = CompletableFuture.failedFuture(exception);
        }
        return sent.handle((result, failure) -> {
            if (failure == null) {
                routeHealth.recordSuccess(clock.getAsLong() - started);
                return CompletableFuture.completedFuture(result);
            }
            routeHealth.recordFailure(RetryPolicy.errorClass(failure), clock.getAsLong());
            if (retry >= policy.maxRetries() || !RetryPolicy.isTransient(failure))
                return CompletableFuture.<InferenceClient.Result>failedFuture(RetryPolicy.unwrap(failure));
            Executor delayed = delays.apply(policy.backoffMillis(retry, jitter.getAsDouble()));
            return CompletableFuture.runAsync(() -> {}, delayed)
                .thenCompose(ignored -> attempt(policy, timeout, king, routeHealth, system, user, retry + 1));
        }).thenCompose(Function.identity());
    }
}
