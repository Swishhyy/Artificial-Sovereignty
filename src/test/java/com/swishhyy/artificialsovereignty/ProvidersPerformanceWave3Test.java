package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.swishhyy.artificialsovereignty.llm.ContextBudget;
import com.swishhyy.artificialsovereignty.llm.ModelList;
import com.swishhyy.artificialsovereignty.llm.ProviderConcurrency;
import com.swishhyy.artificialsovereignty.llm.ProviderHealth;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderUsage;
import com.swishhyy.artificialsovereignty.llm.RequestRecord;
import com.swishhyy.artificialsovereignty.memory.EventJournal;
import com.swishhyy.artificialsovereignty.performance.AsyncStateWriter;
import com.swishhyy.artificialsovereignty.performance.CitizenScheduler;
import com.swishhyy.artificialsovereignty.performance.DirtyKingdoms;
import com.swishhyy.artificialsovereignty.performance.JournalBatcher;
import com.swishhyy.artificialsovereignty.performance.MemoryCensus;
import com.swishhyy.artificialsovereignty.performance.PerformanceMonitor;
import com.swishhyy.artificialsovereignty.performance.PerformanceSettings;
import com.swishhyy.artificialsovereignty.performance.SimulationTier;
import com.swishhyy.artificialsovereignty.performance.WorkBudget;
import com.swishhyy.artificialsovereignty.simulation.AbstractSimulator;
import com.swishhyy.artificialsovereignty.simulation.OfflineRecruitsField;
import com.swishhyy.artificialsovereignty.simulation.ProductionRate;
import com.swishhyy.artificialsovereignty.simulation.Settlement;
import com.swishhyy.artificialsovereignty.simulation.SimulationLedger;
import com.swishhyy.artificialsovereignty.simulation.Transaction;
import com.swishhyy.artificialsovereignty.simulation.UnloadedSimulationSettings;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ProvidersPerformanceWave3Test {
    private static final UnloadedSimulationSettings ENABLED = new UnloadedSimulationSettings(true, 1200, 3, 0.5, true);

    private static ProductionRate wheatRate(long measuredTicks) {
        ProductionRate rate = new ProductionRate(1);
        rate.record("harvest", Map.of("minecraft:wheat", 10, "minecraft:wheat_seeds", 4));
        rate.record("place_block", Map.of("minecraft:wheat_seeds", -2));
        rate.recordTicks(measuredTicks);
        return rate;
    }

    // --- P20: estimated vs confirmed production ---

    @Test void productionRateIgnoresTransfersAndCountsGainsOnlyWhenProducing() {
        ProductionRate rate = new ProductionRate(1);
        rate.record("transfer_items", Map.of("minecraft:wheat", 64));
        rate.record("equip", Map.of("minecraft:iron_axe", -1));
        rate.record("travel", Map.of("minecraft:bread", 3));
        rate.record("eat", Map.of("minecraft:bread", -1));
        rate.record("harvest", Map.of("minecraft:wheat", 5));
        assertEquals(Map.of("minecraft:wheat", 5L), rate.gained);
        assertEquals(Map.of("minecraft:bread", 1L), rate.consumed);
        assertEquals(Set.of("harvest"), rate.sources);
        assertFalse(rate.trusted(), "needs measured work time first");
        rate.recordTicks(ProductionRate.MIN_MEASURED_TICKS);
        assertTrue(rate.trusted());
    }

    @Test void estimateScalesTheMeasuredRateAndIsCappedByCatchUpDays() {
        ProductionRate rate = wheatRate(2400);
        var estimate = AbstractSimulator.estimate(rate, "c", "farm", 0, 24_000, ENABLED, "id-1").orElseThrow();
        // 24000 ticks at half of 10 wheat per 2400 ticks.
        assertEquals(50L, estimate.items.get("minecraft:wheat"));
        assertEquals(10L, estimate.costs.get("minecraft:wheat_seeds"), "seeds planted are a cost; harvest gains are output");
        assertEquals(Transaction.State.PENDING, estimate.state);
        var capped = AbstractSimulator.estimate(rate, "c", "farm", 0, 100 * AbstractSimulator.TICKS_PER_DAY, ENABLED, "id-2").orElseThrow();
        assertEquals(3 * AbstractSimulator.TICKS_PER_DAY, capped.ticks(), "never more than maxCatchUpDays of work");
        assertTrue(AbstractSimulator.estimate(new ProductionRate(1), "c", "farm", 0, 24_000, ENABLED, "x").isEmpty(), "untrusted rate");
    }

    @Test void recomputingFromTheStartKeepsSmallRatesThatPerIntervalRoundingWouldLose() {
        ProductionRate slow = new ProductionRate(1);
        slow.record("harvest", Map.of("minecraft:wheat", 1));
        slow.recordTicks(4800);
        assertTrue(AbstractSimulator.estimate(slow, "c", "farm", 0, 1200, ENABLED, "id").isEmpty(), "an eighth of an item rounds to nothing");
        SimulationLedger ledger = new SimulationLedger();
        String id = "stable";
        for (long now = 1200; now <= 48_000; now += 1200)
            AbstractSimulator.estimate(slow, "c", "farm", 0, now, ENABLED, id).ifPresent(ledger::accrue);
        assertEquals(1, ledger.pending.size(), "one pending estimate per citizen");
        assertEquals(5L, ledger.pending.getFirst().items.get("minecraft:wheat"));
    }

    @Test void settlementIsLimitedByCarriedInputsAndChargesOnlyForWhatWasDelivered() {
        Transaction estimate = new Transaction("t", Transaction.Kind.PRODUCTION, "c", "bake", 1, 0, 2400);
        estimate.items.put("minecraft:bread", 10L);
        estimate.costs.put("minecraft:wheat", 30L);
        Settlement half = Settlement.plan(estimate, Map.of("minecraft:wheat", 15));
        assertEquals(0.5, half.fraction(), 1e-9);
        assertEquals(Map.of("minecraft:bread", 5L), half.deliver());
        assertTrue(Settlement.plan(estimate, Map.of()).empty(), "no inputs, no output");
        // Only 2 of the 5 fitted: inputs are taken for 2 breads, rounded up.
        double share = Settlement.deliveredShare(estimate, Map.of("minecraft:bread", 2L));
        assertEquals(Map.of("minecraft:wheat", 6L), Settlement.inputsFor(estimate, share, Map.of("minecraft:wheat", 15)));
        assertEquals(Map.of("minecraft:wheat", 3L), Settlement.inputsFor(estimate, 1, Map.of("minecraft:wheat", 3)), "never beyond what is carried");
    }

    @Test void settlingIsIdempotentAndRollsBackDepartedCitizens() {
        SimulationLedger ledger = new SimulationLedger();
        Transaction estimate = new Transaction("t1", Transaction.Kind.PRODUCTION, "c1", "farm", 1, 0, 2400);
        assertTrue(ledger.add(estimate));
        assertTrue(ledger.settle(estimate, Transaction.State.CONFIRMED, "delivered", 10));
        assertFalse(ledger.settle(estimate, Transaction.State.CONFIRMED, "again", 11), "replayed settlement does nothing");
        assertFalse(ledger.add(estimate), "a settled ID can never be pending again");
        assertEquals(Transaction.State.CONFIRMED, ledger.settled.getFirst().state);

        Transaction orphan = new Transaction("t2", Transaction.Kind.PRODUCTION, "gone", "farm", 1, 0, 2400);
        ledger.add(orphan);
        ledger.rollBackMissing(Set.of("c1"), 20);
        assertTrue(ledger.pending.isEmpty());
        assertEquals(Transaction.State.ROLLED_BACK, orphan.state);
        assertTrue(ledger.render().contains("rolled_back"));
    }

    @Test void pendingTransactionsAreBoundedAndLabelledAsEstimates() {
        SimulationLedger ledger = new SimulationLedger();
        for (int i = 0; i < SimulationLedger.MAX_PENDING + 5; i++) {
            Transaction estimate = new Transaction("t" + i, Transaction.Kind.PRODUCTION, "c" + i, "farm", 1, 0, 2400);
            estimate.items.put("minecraft:wheat", 1L);
            ledger.add(estimate);
        }
        assertEquals(SimulationLedger.MAX_PENDING, ledger.pending.size());
        assertTrue(ledger.render().startsWith("ESTIMATED, not in any inventory"));
    }

    @Test void offlineRecruitmentNeedsAStandingOrderAFreshSurveyBedsAndBread() {
        SimulationLedger ledger = new SimulationLedger();
        assertNull(ledger.queueRecruitment("r0", 5, 0, 3, 3, 10), "no standing order");
        ledger.standingRecruits = 3;
        assertNull(ledger.queueRecruitment("r0", 5, 0, 3, 3, 10), "no survey yet");
        ledger.survey(4, 2, 5);
        assertNotNull(ledger.queueRecruitment("r1", 5, 0, 3, 3, 10));
        assertNull(ledger.queueRecruitment("r2", 5, 0, 3, 3, 10), "one per game day");
        assertNull(ledger.queueRecruitment("r2", 6, 0, 3, 3, 10), "5 bread pays for one recruit of 3, not two");
        ledger.survey(6, 2, 6);
        assertNotNull(ledger.queueRecruitment("r2", 7, 0, 3, 3, 10));
        ledger.survey(7, 2, 100);
        assertNull(ledger.queueRecruitment("r3", 8, 0, 3, 3, 10), "only two free beds were seen");
        assertEquals(1, ledger.standingRecruits);
        ledger.survey(8, 9, 100);
        assertNull(ledger.queueRecruitment("r3", 20, 0, 3, 3, 10), "survey is too old");
        assertNull(ledger.queueRecruitment("r3", 9, 0, 3, 3, 2), "population caps");
    }

    @Test void offlineRecruitsFieldValidatesTheOrder() {
        assertEquals(3, OfflineRecruitsField.parse(new JsonPrimitive(3)));
        assertThrows(IllegalArgumentException.class, () -> OfflineRecruitsField.parse(new JsonPrimitive(OfflineRecruitsField.MAX_ORDER + 1)));
        assertThrows(IllegalArgumentException.class, () -> OfflineRecruitsField.parse(new JsonPrimitive(1.5)));
        assertThrows(IllegalArgumentException.class, () -> OfflineRecruitsField.parse(new JsonPrimitive("two")));
    }

    @Test void unloadedSimulationIsOffByDefaultAndValidated() {
        var defaults = PerformanceSettings.defaults();
        defaults.validate();
        assertFalse(defaults.unloadedSimulation().enabled());
        assertThrows(IllegalArgumentException.class, () -> new UnloadedSimulationSettings(true, 1200, 3, 1.5, false).validate());
        assertThrows(IllegalArgumentException.class, () -> new UnloadedSimulationSettings(true, 10, 3, 0.5, false).validate());
        assertThrows(IllegalArgumentException.class, () -> new UnloadedSimulationSettings(true, 1200, 99, 0.5, false).validate());
    }

    // --- P20: scheduling, budgets, persistence ---

    @Test void idleCitizensSleepLongerButWakeWhenAssigned() {
        var scheduler = new CitizenScheduler();
        Set<String> ids = Set.of("a");
        Set<String> idle = new java.util.HashSet<>(ids);
        scheduler.due(ids, 0, 10, 1, idle::contains);
        scheduler.ran("a", 0, 400, SimulationTier.NEAR, true);
        assertEquals(1, scheduler.sleeping());
        assertTrue(scheduler.due(ids, 20, 10, 1, idle::contains).isEmpty(), "still asleep while idle");
        idle.clear();
        assertEquals(List.of("a"), scheduler.due(ids, 21, 10, 1, idle::contains), "assigned work wakes it at once");
    }

    @Test void workBudgetCountsOnlyInsideCitizenStepsAndReportsWhatIsSpent() {
        var budget = new WorkBudget();
        var settings = PerformanceSettings.defaults();
        budget.beginTick();
        budget.recordPathfind(1_000_000);
        assertNull(budget.exhausted(settings), "work outside a step is not counted");
        budget.step(() -> {
            for (int i = 0; i < settings.pathfindsPerTick(); i++) budget.recordPathfind(500_000);
        });
        assertEquals("pathfinding", budget.exhausted(settings));
        budget.recordDeferred(3);
        budget.beginTick();
        assertNull(budget.exhausted(settings), "a new tick starts fresh");
        budget.step(() -> budget.recordScan(settings.blockScansPerTick()));
        assertEquals("block scans", budget.exhausted(settings));
        var averages = budget.averages();
        assertEquals(settings.pathfindsPerTick() / 2.0, averages.pathfinds(), 1e-9);
        assertEquals(1.5, averages.deferred(), 1e-9);
    }

    @Test void dirtyTrackingReserializesOnlyChangedKingdomsWithPeriodicFullSaves() {
        var dirty = new DirtyKingdoms(3);
        Map<String, Integer> kingdoms = new LinkedHashMap<>(Map.of("a", 1, "b", 2));
        AtomicInteger serialized = new AtomicInteger();
        java.util.function.Function<Integer, JsonElement> serializer = value -> {
            serialized.incrementAndGet();
            return new JsonPrimitive(value);
        };
        dirty.snapshot(kingdoms, serializer);
        assertEquals(2, dirty.lastReserialized(), "the first save is full");
        kingdoms.put("a", 10);
        dirty.mark("a");
        var trees = dirty.snapshot(kingdoms, serializer);
        assertEquals(1, dirty.lastReserialized());
        assertEquals(10, trees.get("a").getAsInt());
        assertFalse(dirty.anyDirty());
        dirty.snapshot(kingdoms, serializer);
        assertEquals(0, dirty.lastReserialized(), "nothing changed");
        dirty.snapshot(kingdoms, serializer);
        assertEquals(2, dirty.lastReserialized(), "the third save after a full one is full again");
        dirty.markAll();
        dirty.snapshot(kingdoms, serializer);
        assertEquals(2, dirty.lastReserialized());
    }

    @Test void journalBatcherWritesEveryEventInOrder(@TempDir Path directory) throws Exception {
        List<Exception> failures = new ArrayList<>();
        var batcher = new JournalBatcher(failures::add);
        for (int i = 0; i < 50; i++) batcher.append(directory, "north", 1, "event", "summary " + i);
        batcher.flush();
        assertEquals(0, batcher.pending());
        assertTrue(failures.isEmpty(), failures.toString());
        var tail = new EventJournal(directory, "north").tail(1 << 20);
        assertEquals(50, tail.events().size());
        assertEquals("summary 0", tail.events().getFirst().summary());
        assertEquals("summary 49", tail.events().getLast().summary());
    }

    @Test void stateWriterSerializesOnItsOwnThreadAndRecordsTheSize(@TempDir Path directory) {
        List<String> written = new ArrayList<>();
        var writer = new AsyncStateWriter((path, text) -> written.add(text), failure -> fail(failure));
        writer.flush(directory.resolve("state.json"), () -> "{\"k\":1}");
        assertEquals(List.of("{\"k\":1}"), written);
        assertEquals(7, writer.lastWrittenCharacters());
    }

    @Test void memoryCensusMeasuresEachSubsystem() {
        JsonObject first = JsonParser.parseString("{\"templates\":{\"farm\":\"xxxxxxxx\"},\"memory\":\"ab\"}").getAsJsonObject();
        JsonObject second = JsonParser.parseString("{\"templates\":{}}").getAsJsonObject();
        var sizes = MemoryCensus.sizes(List.of(first, second));
        assertEquals("{\"farm\":\"xxxxxxxx\"}".length() + 2L, sizes.get("templates"));
        String rendered = MemoryCensus.render(sizes, 4, 2048, 9);
        assertTrue(rendered.contains("largest: templates"), rendered);
        assertTrue(rendered.contains("journal events queued 4"), rendered);
    }

    @Test void hardwareFindingsUseMeasuredHeapCpuPathfindingAndInference() {
        var work = new WorkBudget.Averages(5, 20, 1000, 1, 0);
        var stressed = new com.swishhyy.artificialsovereignty.performance.ServerCensus(6, 2, 2, 3, 40,
            95, 100, 4, 6.5, "");
        String findings = String.join("; ", PerformanceMonitorAccess.findings(stressed, work));
        assertTrue(findings.contains("heap is 95% full"), findings);
        assertTrue(findings.contains("load 6.50 on 4 cores"), findings);
        assertTrue(findings.contains("path searches take 20.00 ms"), findings);
        assertTrue(findings.contains("6 Kings wait on 2 inference slots"), findings);
        var calm = new com.swishhyy.artificialsovereignty.performance.ServerCensus(0, 0, 2, 1, 2, 10, 100, 8, 0.5, "");
        assertEquals(List.of("no machine limit measured on 8 cores"),
            PerformanceMonitorAccess.findings(calm, new WorkBudget.Averages(0, 0, 0, 0, 0)));
    }

    /** Package bridge: the findings are package-private in performance. */
    private static final class PerformanceMonitorAccess {
        static List<String> findings(com.swishhyy.artificialsovereignty.performance.ServerCensus census, WorkBudget.Averages work) {
            var monitor = new PerformanceMonitor(PerformanceSettings.defaults());
            monitor.recordModTick(1_000_000, 1);
            long[] ticks = new long[100];
            java.util.Arrays.fill(ticks, 10_000_000);
            String report = monitor.report(ticks, 20, census, work);
            String hardware = report.substring(report.indexOf("Hardware: ", report.indexOf("Recommendation:")) + "Hardware: ".length());
            return List.of(hardware.substring(0, hardware.length() - 1).split("; "));
        }
    }

    // --- P19: providers ---

    @Test void contextBudgetTrimsTheMiddleOfAnOversizedObservation() {
        String system = "s".repeat(1000);
        String user = "HEAD" + "x".repeat(50_000) + "TAIL";
        var fitted = ContextBudget.fit(system, user, 21_000);
        assertTrue(system.length() + fitted.user().length() <= 21_000);
        assertTrue(fitted.user().startsWith("HEAD") && fitted.user().endsWith("TAIL"));
        assertTrue(fitted.omittedCharacters() > 0 && fitted.user().contains("omitted"));
        assertEquals(0, ContextBudget.fit(system, "short", 21_000).omittedCharacters());
        assertThrows(IllegalArgumentException.class, () -> ContextBudget.fit("s".repeat(20_000), user, 21_000));
    }

    @Test void modelListingsAreParsedBoundedAndSanitized() {
        assertEquals(List.of("llama3:8b", "qwen2.5"), ModelList.parse("ollama",
            "{\"models\":[{\"name\":\"qwen2.5\"},{\"name\":\"llama3:8b\"},{\"name\":\"bad name; rm -rf\"}]}"));
        assertEquals(List.of("gpt-4o"), ModelList.parse("openai", "{\"data\":[{\"id\":\"gpt-4o\"}]}"));
        assertEquals(List.of("gemini-2.0-flash"), ModelList.parse("gemini",
            "{\"models\":[{\"name\":\"models/gemini-2.0-flash\",\"supportedGenerationMethods\":[\"generateContent\"]},"
                + "{\"name\":\"models/embedding\",\"supportedGenerationMethods\":[\"embedContent\"]}]}"));
        assertThrows(IllegalArgumentException.class, () -> ModelList.parse("openai", "not json"));
        assertThrows(IllegalArgumentException.class, () -> ModelList.path("cli"));
    }

    @Test void pricingCostBudgetsAndUsageHistoryAreTracked() {
        var price = new ProviderSettings.ModelPrice(2.0, 8.0);
        assertEquals(0.002 + 0.008, price.cost(1000, 1000), 1e-12);
        var usage = new ProviderUsage();
        usage.recordRequest(10);
        usage.recordCost(10, 0.6);
        assertTrue(usage.allows(10, 0, 0, 1.0));
        usage.recordCost(10, 0.5);
        assertFalse(usage.allows(10, 0, 0, 1.0), "cost budget reached");
        assertTrue(usage.allows(11, 0, 0, 1.0), "a new day starts a new budget");
        assertEquals(1, usage.history().size());
        assertEquals(1.1, usage.history().getFirst().cost(), 1e-9);
        for (int i = 0; i < ProviderUsage.RECENT_REQUESTS + 5; i++)
            usage.log(new RequestRecord(i, "primary", "ollama", "m", 5, -1, -1, 0, "accepted", null, false, 0));
        assertEquals(ProviderUsage.RECENT_REQUESTS, usage.recent().size(), "request diagnostics are a bounded ring");
        assertTrue(usage.describe(3, 2).contains("tokens=unreported"));
    }

    @Test void providerConcurrencyAndLatencyPercentiles() {
        var concurrency = new ProviderConcurrency();
        assertTrue(concurrency.tryAcquire("ollama@x", 1));
        assertFalse(concurrency.tryAcquire("ollama@x", 1), "per-endpoint limit");
        assertTrue(concurrency.tryAcquire("openai@y", 1), "other endpoints are independent");
        concurrency.release("ollama@x");
        assertTrue(concurrency.hasCapacity("ollama@x", 1));
        var health = new ProviderHealth();
        assertEquals(-1, health.latencyPercentile(50));
        for (int ms = 1; ms <= 100; ms++) health.recordSuccess(ms);
        assertEquals(100, health.latencyPercentile(100));
        assertTrue(health.latencyPercentile(50) < health.latencyPercentile(95));
    }
}
