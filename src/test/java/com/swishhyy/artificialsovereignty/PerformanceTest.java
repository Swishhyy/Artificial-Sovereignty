package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.performance.AdaptiveThrottle;
import com.swishhyy.artificialsovereignty.performance.AsyncStateWriter;
import com.swishhyy.artificialsovereignty.performance.CitizenScheduler;
import com.swishhyy.artificialsovereignty.performance.PerformanceMonitor;
import com.swishhyy.artificialsovereignty.performance.PerformanceSettings;
import com.swishhyy.artificialsovereignty.performance.SimulationTier;
import com.swishhyy.artificialsovereignty.performance.TickTimeSummary;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PerformanceTest {
    private static final PerformanceSettings DEFAULTS = PerformanceSettings.defaults();

    private static Set<String> citizens(int count) {
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < count; i++) ids.add("citizen-" + i);
        return ids;
    }

    @Test void schedulerRespectsBudgetAndServesEveryoneEqually() {
        var scheduler = new CitizenScheduler();
        Set<String> ids = citizens(60); // demand of 3 per tick exceeds the budget
        Map<String, Integer> runs = new HashMap<>();
        int budget = 2;
        for (long tick = 0; tick < 2000; tick++) {
            List<String> due = scheduler.due(ids, tick, budget, 20);
            assertTrue(due.size() <= budget);
            for (String id : due) {
                runs.merge(id, 1, Integer::sum);
                scheduler.ran(id, tick, 20, SimulationTier.NEAR);
            }
        }
        assertEquals(ids, runs.keySet(), "no citizen starves");
        int min = runs.values().stream().min(Integer::compare).orElseThrow();
        int max = runs.values().stream().max(Integer::compare).orElseThrow();
        assertTrue(max - min <= 1, "runs differ by at most one: " + runs);
    }

    @Test void schedulerSpreadsCitizensAcrossTicksWhenBudgetAllows() {
        var scheduler = new CitizenScheduler();
        Set<String> ids = citizens(40);
        int busiestTick = 0;
        for (long tick = 0; tick < 100; tick++) {
            List<String> due = scheduler.due(ids, tick, 1000, 20);
            busiestTick = Math.max(busiestTick, due.size());
            for (String id : due) scheduler.ran(id, tick, 20, SimulationTier.NEAR);
        }
        assertTrue(busiestTick < ids.size(), "updates are not all on one tick");
    }

    @Test void deferredCitizenRunsBeforeLaterOnes() {
        var scheduler = new CitizenScheduler();
        Set<String> ids = new LinkedHashSet<>(List.of("a", "b"));
        scheduler.due(ids, 0, 0, 1);
        scheduler.ran("a", 0, 5, SimulationTier.NEAR);
        scheduler.ran("b", 0, 3, SimulationTier.NEAR);
        assertEquals(List.of("b"), scheduler.due(ids, 10, 1, 1), "most overdue first");
    }

    @Test void schedulerForgetsRemovedCitizensAndCountsTiers() {
        var scheduler = new CitizenScheduler();
        Set<String> ids = new LinkedHashSet<>(List.of("a", "b", "c"));
        scheduler.due(ids, 0, 10, 1);
        scheduler.ran("a", 0, 20, SimulationTier.NEAR);
        scheduler.ran("b", 0, 20, SimulationTier.FAR);
        scheduler.ran("c", 0, 20, SimulationTier.UNLOADED);
        scheduler.due(Set.of("a", "b"), 1, 10, 1);
        assertEquals(2, scheduler.tracked());
        var counts = scheduler.tierCounts();
        assertEquals(1, counts.get(SimulationTier.NEAR));
        assertEquals(1, counts.get(SimulationTier.FAR));
        assertEquals(0, counts.get(SimulationTier.UNLOADED));
    }

    @Test void tiersFollowDistanceToNearestPlayer() {
        assertEquals(SimulationTier.UNLOADED, SimulationTier.classify(false, 0, 64));
        assertEquals(SimulationTier.NEAR, SimulationTier.classify(true, 64 * 64, 64));
        assertEquals(SimulationTier.FAR, SimulationTier.classify(true, 64 * 64 + 1, 64));
        assertEquals(SimulationTier.FAR, SimulationTier.classify(true, Double.POSITIVE_INFINITY, 64));
    }

    @Test void intervalsScaleWithTierHungerAndThrottle() {
        var monitor = new PerformanceMonitor(DEFAULTS);
        assertEquals(20, monitor.interval(SimulationTier.NEAR, false));
        assertEquals(60, monitor.interval(SimulationTier.NEAR, true));
        assertEquals(60, monitor.interval(SimulationTier.FAR, false));
        assertEquals(100, monitor.interval(SimulationTier.UNLOADED, true));
        long[] slow = new long[100];
        java.util.Arrays.fill(slow, 49_000_000L);
        monitor.updateThrottle(slow);
        assertEquals(DEFAULTS.severeSlowdown(), monitor.throttleMultiplier());
        assertEquals(20 * DEFAULTS.severeSlowdown(), monitor.interval(SimulationTier.NEAR, false));
    }

    @Test void rollingStatisticsIgnoreUnfilledSamples() {
        long[] samples = new long[100];
        for (int i = 0; i < 20; i++) samples[i] = (i + 1) * 1_000_000L;
        var summary = TickTimeSummary.of(samples);
        assertEquals(20, summary.samples());
        assertEquals(10.5, summary.averageMs(), 1e-9);
        assertEquals(19.0, summary.p95Ms(), 1e-9);
        assertEquals(20.0, summary.peakMs(), 1e-9);
        assertEquals(0, TickTimeSummary.of(new long[100]).samples());
    }

    @Test void throttleEngagesImmediatelyAndRecoversWithHysteresis() {
        var throttle = new AdaptiveThrottle();
        throttle.update(30, DEFAULTS);
        assertEquals(1, throttle.multiplier(DEFAULTS));
        throttle.update(41, DEFAULTS);
        assertEquals(DEFAULTS.elevatedSlowdown(), throttle.multiplier(DEFAULTS));
        throttle.update(38, DEFAULTS);
        assertEquals(DEFAULTS.elevatedSlowdown(), throttle.multiplier(DEFAULTS), "just under the threshold keeps throttling");
        throttle.update(50, DEFAULTS);
        assertEquals(DEFAULTS.severeSlowdown(), throttle.multiplier(DEFAULTS));
        throttle.update(30, DEFAULTS);
        assertEquals(1, throttle.multiplier(DEFAULTS), "far below both thresholds fully recovers");
    }

    @Test void settingsDefaultMissingFieldsAndRejectBadOrdering(@TempDir Path directory) throws Exception {
        Files.createDirectories(directory.resolve(PerformanceSettings.FILE_NAME).getParent());
        Files.writeString(directory.resolve(PerformanceSettings.FILE_NAME), "{\"citizenUpdatesPerTick\":4}");
        var loaded = PerformanceSettings.load(directory);
        assertEquals(4, loaded.citizenUpdatesPerTick());
        assertEquals(DEFAULTS.farIntervalTicks(), loaded.farIntervalTicks());
        assertThrows(IllegalArgumentException.class, () -> new PerformanceSettings(8, 64, 20, 60, 100, 50, 40, 2, 4).validate());
        assertThrows(IllegalArgumentException.class, () -> new PerformanceSettings(8, 64, 10, 60, 100, 40, 48, 2, 4).validate());
        assertThrows(IllegalArgumentException.class, () -> new PerformanceSettings(8, 64, 60, 20, 100, 40, 48, 2, 4).validate());
        DEFAULTS.validate();
    }

    @Test void reportNeverPromisesAPopulation() {
        var monitor = new PerformanceMonitor(DEFAULTS);
        for (int i = 0; i < 100; i++) monitor.recordModTick(200_000L, 2);
        long[] server = new long[100];
        java.util.Arrays.fill(server, 10_000_000L);
        var noWork = new com.swishhyy.artificialsovereignty.performance.WorkBudget.Averages(0, 0, 0, 0, 0);
        String report = monitor.report(server, 20f, new com.swishhyy.artificialsovereignty.performance.ServerCensus(
            1, 1, 2, 1, 2, 1L << 30, 4L << 30, 4, 0.5, ""), noWork);
        assertTrue(report.contains("TPS ~20.0"), report);
        assertTrue(report.contains("requests pending 1"), report);
        assertTrue(report.contains("Estimate only"), report);
        java.util.Arrays.fill(server, 70_000_000L);
        assertTrue(monitor.report(server, 20f, new com.swishhyy.artificialsovereignty.performance.ServerCensus(
            0, 0, 2, 0, 0, 0, 1, 4, -1, ""), noWork).contains("exceed the 50 ms budget"));
    }

    @Test void asyncWriterKeepsOrderWritesNewestAndFlushes(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("state.json");
        List<String> written = new ArrayList<>();
        var gate = new CountDownLatch(1);
        var writer = new AsyncStateWriter((path, text) -> {
            try { gate.await(); } catch (InterruptedException e) { throw new IllegalStateException(e); }
            synchronized (written) { written.add(text); }
            Files.writeString(path, text);
        }, failure -> fail(failure));
        writer.submit(file, "first");
        writer.submit(file, "second");
        writer.submit(file, "third");
        gate.countDown();
        writer.flush(file, () -> "final");
        assertEquals("final", Files.readString(file));
        assertEquals("final", written.getLast());
        assertTrue(written.size() <= 4);
    }

    @Test void asyncWriterReportsFailures(@TempDir Path directory) {
        List<Exception> failures = new ArrayList<>();
        var writer = new AsyncStateWriter((path, text) -> { throw new java.io.IOException("disk full"); },
            failure -> { synchronized (failures) { failures.add(failure); } });
        writer.flush(directory.resolve("state.json"), () -> "x");
        assertEquals(1, failures.size());
        assertEquals("disk full", failures.getFirst().getMessage());
    }
}
