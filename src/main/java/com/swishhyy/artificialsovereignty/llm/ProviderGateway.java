package com.swishhyy.artificialsovereignty.llm;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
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

    public record Outcome(InferenceClient.Result result, boolean usedFallback) {}

    private static final String PRIMARY = "primary";
    private static final String FALLBACK = "fallback";

    private final Transport transport;
    private final LongFunction<Executor> delays;
    private final LongSupplier clock;
    private final DoubleSupplier jitter;
    private final Map<String, ProviderHealth> health = new ConcurrentHashMap<>();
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
        return new ProviderGateway(settings, new InferenceClient()::request,
            millis -> CompletableFuture.delayedExecutor(millis, TimeUnit.MILLISECONDS, InferenceClient.BLOCKING_IO),
            System::currentTimeMillis, () -> ThreadLocalRandom.current().nextDouble());
    }

    public ProviderSettings settings() { return settings; }

    public void configure(ProviderSettings updated) { settings = updated; }

    public CompletableFuture<Outcome> request(ModConfiguration.King primary, String system, String user) {
        ProviderSettings current = settings;
        boolean useFallback = fallbackActive(current, primary);
        ModConfiguration.King target = useFallback ? current.fallbackFor(primary) : primary;
        return attempt(current.retryPolicy(), timeout(current), target,
                route(primary.id(), useFallback ? FALLBACK : PRIMARY), system, user, 0)
            .thenApply(result -> new Outcome(result, useFallback));
    }

    /** One request to the primary provider without retries, for operator diagnostics. */
    public CompletableFuture<InferenceClient.Result> probe(ModConfiguration.King primary, String system, String user) {
        return attempt(new RetryPolicy(0, 0, 0), timeout(settings), primary, route(primary.id(), PRIMARY), system, user, 0);
    }

    public String healthReport(ModConfiguration.King primary) {
        ProviderSettings current = settings;
        StringBuilder report = new StringBuilder("primary ").append(primary.provider()).append('/').append(primary.model())
            .append(": ").append(route(primary.id(), PRIMARY).describe());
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
