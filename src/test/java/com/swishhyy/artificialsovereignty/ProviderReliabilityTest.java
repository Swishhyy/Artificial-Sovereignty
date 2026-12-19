package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.llm.CorrectionPrompt;
import com.swishhyy.artificialsovereignty.llm.InferenceClient;
import com.swishhyy.artificialsovereignty.llm.JsonExtraction;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.llm.ProviderGateway;
import com.swishhyy.artificialsovereignty.llm.ProviderHttpException;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderUsage;
import com.swishhyy.artificialsovereignty.llm.RetryPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;

class ProviderReliabilityTest {
    private static final ModConfiguration.King PRIMARY = new ModConfiguration.King("king_1", true, "ollama", "primary-model",
        "http://127.0.0.1:11434", "", List.of(), 1, 10, "succession");
    private static final ProviderSettings.ProviderReference FALLBACK = new ProviderSettings.ProviderReference(
        "openai", "fallback-model", "https://api.example.test/v1", "FALLBACK_KEY", null);

    private static ProviderSettings settings(int maxRetries, ProviderSettings.ProviderReference fallback) {
        return new ProviderSettings(maxRetries, 1000, 30_000, 30, 3, 60,
            fallback == null ? Map.of() : Map.of("king_1", new ProviderSettings.KingPolicy(0, 0, fallback)));
    }

    /** Scripted transport: each call pops the next outcome; a null entry means success. */
    private static final class ScriptedTransport implements ProviderGateway.Transport {
        final List<Throwable> script;
        final List<String> models = new ArrayList<>();
        ScriptedTransport(Throwable... script) { this.script = new ArrayList<>(java.util.Arrays.asList(script)); }
        ScriptedTransport(List<Throwable> script) { this.script = new ArrayList<>(script); }

        @Override public CompletableFuture<InferenceClient.Result> send(ModConfiguration.King king, String system, String user, java.time.Duration timeout) {
            models.add(king.model());
            Throwable next = script.isEmpty() ? null : script.removeFirst();
            return next == null ? CompletableFuture.completedFuture(new InferenceClient.Result("{}", 1, 1))
                : CompletableFuture.failedFuture(next);
        }
    }

    private static ProviderGateway gateway(ProviderSettings settings, ProviderGateway.Transport transport,
                                           List<Long> delays, AtomicLong clock) {
        return new ProviderGateway(settings, transport, millis -> { delays.add(millis); return Runnable::run; },
            clock::get, () -> 0.0);
    }

    @Test void backoffDoublesWithJitterAndIsCapped() {
        var policy = new RetryPolicy(5, 1000, 30_000);
        assertEquals(500, policy.backoffMillis(0, 0));
        assertEquals(1000, policy.backoffMillis(0, 1));
        assertEquals(1000, policy.backoffMillis(1, 0));
        assertEquals(4000, policy.backoffMillis(3, 0));
        assertEquals(6000, policy.backoffMillis(3, 0.5));
        assertEquals(15_000, policy.backoffMillis(10, 0));
        assertEquals(30_000, policy.backoffMillis(60, 1));
    }

    @Test void onlyTransientFailuresAreRetryable() {
        for (int status : new int[] {408, 429, 500, 502, 503})
            assertTrue(RetryPolicy.isTransient(new ProviderHttpException(status)), "status " + status);
        for (int status : new int[] {400, 401, 403, 404})
            assertFalse(RetryPolicy.isTransient(new ProviderHttpException(status)), "status " + status);
        assertTrue(RetryPolicy.isTransient(new HttpTimeoutException("slow")));
        assertTrue(RetryPolicy.isTransient(new ConnectException("refused")));
        assertTrue(RetryPolicy.isTransient(new TimeoutException()));
        assertTrue(RetryPolicy.isTransient(new CompletionException(new ProviderHttpException(503))));
        assertFalse(RetryPolicy.isTransient(new IllegalArgumentException("Missing provider key")));
        assertEquals("http_429", RetryPolicy.errorClass(new CompletionException(new ProviderHttpException(429))));
    }

    @Test void transientFailuresAreRetriedWithBackoffThenSucceed() {
        var delays = new ArrayList<Long>();
        var transport = new ScriptedTransport(new ProviderHttpException(503), new ConnectException("refused"), null);
        var outcome = gateway(settings(2, null), transport, delays, new AtomicLong()).request(PRIMARY, "s", "u").join();
        assertFalse(outcome.usedFallback());
        assertEquals(3, transport.models.size());
        assertEquals(List.of(500L, 1000L), delays);
    }

    @Test void retriesAreBoundedAndAuthErrorsAreNotRetried() {
        var delays = new ArrayList<Long>();
        var failing = new ScriptedTransport(java.util.Collections.nCopies(10, new ProviderHttpException(503)));
        var exception = assertThrows(CompletionException.class,
            () -> gateway(settings(2, null), failing, delays, new AtomicLong()).request(PRIMARY, "s", "u").join());
        assertInstanceOf(ProviderHttpException.class, exception.getCause());
        assertEquals(3, failing.models.size());

        var unauthorized = new ScriptedTransport(new ProviderHttpException(401), null);
        assertThrows(CompletionException.class,
            () -> gateway(settings(2, null), unauthorized, new ArrayList<>(), new AtomicLong()).request(PRIMARY, "s", "u").join());
        assertEquals(1, unauthorized.models.size());
    }

    @Test void unhealthyPrimaryUsesFallbackUntilCooldownPasses() {
        var clock = new AtomicLong(1_000_000);
        var transport = new ScriptedTransport(new ProviderHttpException(500), new ProviderHttpException(500), new ProviderHttpException(500));
        var gateway = gateway(settings(2, FALLBACK), transport, new ArrayList<>(), clock);
        assertThrows(CompletionException.class, () -> gateway.request(PRIMARY, "s", "u").join());
        assertTrue(gateway.healthReport(PRIMARY).contains("consecutiveFailures=3"));

        var routed = gateway.request(PRIMARY, "s", "u").join();
        assertTrue(routed.usedFallback());
        assertEquals("fallback-model", transport.models.getLast());
        assertTrue(gateway.healthReport(PRIMARY).contains("active route: fallback"));

        clock.addAndGet(61_000);
        assertFalse(gateway.request(PRIMARY, "s", "u").join().usedFallback());
        assertEquals("primary-model", transport.models.getLast());
    }

    @Test void probeMakesExactlyOneRequest() {
        var transport = new ScriptedTransport(new ProviderHttpException(503), null);
        assertThrows(CompletionException.class,
            () -> gateway(settings(3, null), transport, new ArrayList<>(), new AtomicLong()).probe(PRIMARY, "s", "u").join());
        assertEquals(1, transport.models.size());
    }

    @Test void dailyBudgetsLimitRequestsAndTokensAndResetEachDay() {
        var usage = new ProviderUsage();
        assertTrue(usage.allows(10, 2, 0));
        usage.recordRequest(10);
        usage.recordRequest(10);
        assertFalse(usage.allows(10, 2, 0));
        assertTrue(usage.allows(10, 0, 0), "zero is unlimited");
        assertTrue(usage.allows(11, 2, 0), "a new day resets the count");

        usage.recordTokens(11, 900);
        assertTrue(usage.allows(11, 0, 1000));
        usage.recordTokens(11, 100);
        assertFalse(usage.allows(11, 0, 1000));

        assertTrue(usage.claimExhaustionNotice(11));
        assertFalse(usage.claimExhaustionNotice(11), "exhaustion is reported once per day");
        assertTrue(usage.claimExhaustionNotice(12));
        assertEquals(1, ProviderUsage.utcDay(86_400_000L));
        assertEquals(3, ProviderUsage.estimateTokens(9));
    }

    @Test void extractsTheFirstBalancedJsonObject() {
        assertEquals("{\"a\":1}", JsonExtraction.firstObject("```json\n{\"a\":1}\n```"));
        assertEquals("{\"m\":\"x } { \\\" y\",\"n\":{\"k\":[1]}}",
            JsonExtraction.firstObject("Here is my decision: {\"m\":\"x } { \\\" y\",\"n\":{\"k\":[1]}} Thanks! {\"b\":2}"));
        assertThrows(IllegalArgumentException.class, () -> JsonExtraction.firstObject("no json here"));
        assertThrows(IllegalArgumentException.class, () -> JsonExtraction.firstObject("{\"a\":{"));
        assertThrows(IllegalArgumentException.class, () -> JsonExtraction.firstObject("{" + " ".repeat(JsonExtraction.MAX_RAW_CHARACTERS) + "}"));
        assertEquals("keep", KingDecision.parse("Sure!\n```json\n{\"objective\":\"keep\"}\n```").get("objective").getAsString());
    }

    @Test void correctionIsBoundedToOneFollowUp() {
        String raw = "x".repeat(CorrectionPrompt.MAX_ECHOED_OUTPUT + 500);
        String followUp = CorrectionPrompt.followUp("observation", "Unknown decision field: foo", raw, false);
        assertNotNull(followUp);
        assertTrue(followUp.startsWith("observation"));
        assertTrue(followUp.contains("Unknown decision field: foo"));
        assertTrue(followUp.length() < raw.length() + 500, "raw output is truncated");
        assertNull(CorrectionPrompt.followUp("observation", "still wrong", raw, true));

        var usage = new ProviderUsage();
        usage.recordRejection("r".repeat(1000));
        assertEquals(ProviderUsage.MAX_REJECTION_CHARACTERS, usage.lastRejection.length());
        usage.recordRejection(null);
        assertNull(usage.lastRejection);
    }

    @Test void settingsRejectSecretsAndUnsafeFallbacks() {
        ProviderSettings.defaults().validate();
        settings(2, FALLBACK).validate();
        assertThrows(IllegalArgumentException.class, () -> settings(2, new ProviderSettings.ProviderReference(
            "openai", "m", "https://api.example.test/v1", "sk-live-1234-secret", null)).validate());
        assertThrows(IllegalArgumentException.class, () -> settings(2, new ProviderSettings.ProviderReference(
            "openai", "m", "https://user:pass@api.example.test/v1", "KEY", null)).validate());
        assertThrows(IllegalArgumentException.class, () -> settings(2, new ProviderSettings.ProviderReference(
            "cli", "m", "", "", List.of())).validate());
        assertThrows(IllegalArgumentException.class, () -> settings(9, null).validate());
        var cli = settings(2, new ProviderSettings.ProviderReference("cli", "m", null, null, List.of("/usr/bin/model", "--json")));
        cli.validate();
        assertEquals(List.of("/usr/bin/model", "--json"), cli.fallbackFor(PRIMARY).cliCommand());
    }

    @Test void partialSettingsFileLoadsWithDefaults(@TempDir Path directory) throws Exception {
        Files.writeString(directory.resolve(ProviderSettings.FILE_NAME),
            "{\"kings\":{\"king_1\":{\"dailyRequestBudget\":40,\"dailyTokenBudget\":200000}}}");
        var loaded = ProviderSettings.load(directory);
        assertEquals(2, loaded.maxRetries());
        assertEquals(40, loaded.policy("king_1").dailyRequestBudget());
        assertEquals(0, loaded.policy("king_2").dailyRequestBudget());
        assertNull(loaded.fallbackFor(PRIMARY));
    }
}
