package com.swishhyy.artificialsovereignty.performance;

import com.swishhyy.artificialsovereignty.simulation.UnloadedSimulationSettings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Measures the mod's own tick cost, tracks server MSPT for throttling, and schedules citizen
 * updates. Minecraft-free: the caller passes in server tick samples and runtime figures.
 */
public final class PerformanceMonitor {
    /** Same window length as the server's own tick-time samples. */
    static final int WINDOW_TICKS = 100;
    /** A hungry citizen steps a third as often, as before staggering. */
    public static final int HUNGRY_SLOWDOWN = 3;
    /** Share of measured headroom the recommendation is willing to spend. */
    static final double HEADROOM_SAFETY = 0.5;
    /** Heap share above which more memory is recommended. */
    static final double HEAP_PRESSURE = 0.85;
    /** System load per core above which the CPU is considered saturated. */
    static final double CPU_SATURATION = 1.0;
    /** Share of the tick budget path searches may take before they are called out. */
    static final double PATHFINDING_SHARE = 0.25;
    private static final double MILLIS_PER_SECOND = 1000.0;
    private static final double BYTES_PER_GIB = 1024.0 * 1024.0 * 1024.0;

    private final CitizenScheduler scheduler = new CitizenScheduler();
    private final AdaptiveThrottle throttle = new AdaptiveThrottle();
    private final long[] modTickNanos = new long[WINDOW_TICKS];
    private final int[] modTickUpdates = new int[WINDOW_TICKS];
    private int cursor;
    private PerformanceSettings settings;

    public PerformanceMonitor(PerformanceSettings settings) {
        apply(settings);
    }

    public PerformanceSettings settings() { return settings; }
    public CitizenScheduler scheduler() { return scheduler; }

    public void apply(PerformanceSettings updated) {
        settings = updated;
        UnloadedSimulationSettings.activate(updated.unloadedSimulation());
    }

    public void reset() {
        scheduler.clear();
        WorkBudget.CITIZEN_WORK.reset();
        throttle.reset();
        Arrays.fill(modTickNanos, 0);
        Arrays.fill(modTickUpdates, 0);
    }

    public void recordModTick(long nanos, int citizenUpdates) {
        modTickNanos[cursor] = Math.max(1, nanos);
        modTickUpdates[cursor] = citizenUpdates;
        cursor = (cursor + 1) % WINDOW_TICKS;
    }

    public void updateThrottle(long[] serverTickNanos) {
        TickTimeSummary server = TickTimeSummary.of(serverTickNanos);
        if (server.samples() > 0) throttle.update(server.averageMs(), settings);
    }

    public int throttleMultiplier() { return throttle.multiplier(settings); }

    /** Ticks until a citizen is next due after an update in the given tier. */
    public int interval(SimulationTier tier, boolean hungry) {
        return tier.baseInterval(settings) * throttleMultiplier() * (hungry && tier.loaded() ? HUNGRY_SLOWDOWN : 1);
    }

    public String report(long[] serverTickNanos, float tickRate, ServerCensus census, WorkBudget.Averages work) {
        TickTimeSummary server = TickTimeSummary.of(serverTickNanos);
        TickTimeSummary mod = TickTimeSummary.of(modTickNanos);
        double updatesPerTick = averageUpdatesPerTick();
        double tps = server.averageMs() <= 0 ? tickRate : Math.min(tickRate, MILLIS_PER_SECOND / server.averageMs());
        Map<SimulationTier, Integer> tiers = scheduler.tierCounts();
        int awaiting = scheduler.tracked() - tiers.values().stream().mapToInt(Integer::intValue).sum();
        double budgetMs = MILLIS_PER_SECOND / tickRate;
        return String.format(Locale.ROOT, """
            Artificial Sovereignty performance:
            Server MSPT avg %.2f / p95 %.2f / peak %.2f ms over %d ticks; TPS ~%.1f (target %.1f)
            Mod tick time avg %.3f / p95 %.3f / peak %.3f ms; citizen updates per tick avg %.2f (budget %d)
            Citizens: near %d, far %d, unloaded %d, abstract %d, idle asleep %d, awaiting first update %d; throttle x%d
            Citizen work per tick avg: %.2f path searches (%.3f ms, budget %d), %.0f blocks scanned (budget %d), %.2f block changes (budget %d), %.2f citizens deferred
            Kings: %d kingdoms, %d citizens; requests pending %d, in flight %d of %d
            Hardware: %d cores, load %s; heap %.2f / %.2f GiB
            Memory: %s
            Recommendation: %s""",
            server.averageMs(), server.p95Ms(), server.peakMs(), server.samples(), tps, tickRate,
            mod.averageMs(), mod.p95Ms(), mod.peakMs(), updatesPerTick, settings.citizenUpdatesPerTick(),
            tiers.get(SimulationTier.NEAR), tiers.get(SimulationTier.FAR), tiers.get(SimulationTier.UNLOADED), tiers.get(SimulationTier.ABSTRACT),
            scheduler.sleeping(), awaiting, throttleMultiplier(),
            work.pathfinds(), work.pathfindMs(), settings.pathfindsPerTick(), work.scanned(), settings.blockScansPerTick(),
            work.placements(), settings.blockPlacementsPerTick(), work.deferred(),
            census.kingdoms(), census.citizens(), census.pendingRequests(), census.inFlightRequests(), census.maxConcurrentRequests(),
            census.processors(), census.systemLoad() < 0 ? "unavailable" : String.format(Locale.ROOT, "%.2f", census.systemLoad()),
            census.heapUsed() / BYTES_PER_GIB, census.heapMax() / BYTES_PER_GIB, census.memory(),
            recommend(server, mod, updatesPerTick, budgetMs, throttleMultiplier(), census, work));
    }

    private double averageUpdatesPerTick() {
        int ticks = 0;
        long updates = 0;
        for (int i = 0; i < WINDOW_TICKS; i++) {
            if (modTickNanos[i] == 0) continue;
            ticks++;
            updates += modTickUpdates[i];
        }
        return ticks == 0 ? 0 : (double) updates / ticks;
    }

    /** Advice from measured numbers only; never a guaranteed population. */
    static String recommend(TickTimeSummary server, TickTimeSummary mod, double updatesPerTick, double budgetMs, int throttle,
                            ServerCensus census, WorkBudget.Averages work) {
        List<String> hardware = hardwareFindings(census, work, mod, budgetMs);
        String suffix = hardware.isEmpty() ? "" : " Hardware: " + String.join("; ", hardware) + ".";
        if (server.samples() == 0 || mod.samples() == 0) return "not enough samples yet; check again in a few seconds." + suffix;
        if (server.p95Ms() > budgetMs) {
            String share = String.format(Locale.ROOT, "the mod averages %.2f of %.2f ms", mod.averageMs(), server.averageMs());
            return "server ticks exceed the " + Math.round(budgetMs) + " ms budget at p95 (" + share
                + "). Lower citizenUpdatesPerTick, farIntervalTicks or the work budgets, cap population, or reduce view/simulation distance." + suffix;
        }
        if (throttle > 1)
            return "citizen updates are throttled x" + throttle + " because average MSPT crossed a threshold; growth will slow citizens further." + suffix;
        double headroom = (budgetMs - server.p95Ms()) * HEADROOM_SAFETY;
        if (updatesPerTick <= 0)
            return String.format(Locale.ROOT, "%.1f ms p95 headroom; no citizen updates measured yet, so no per-citizen cost estimate.", budgetMs - server.p95Ms()) + suffix;
        double costPerUpdate = mod.averageMs() / updatesPerTick;
        long extra = (long) Math.floor(headroom / costPerUpdate);
        String perKingdom = census.kingdoms() == 0 ? "" : String.format(Locale.ROOT, " (%.1f citizens per kingdom now)", (double) census.citizens() / census.kingdoms());
        return String.format(Locale.ROOT, "%.1f ms p95 headroom; at the measured ~%.3f ms per citizen update, about %d more updates per tick fit in half of it%s."
            + " Estimate only: villager AI, pathfinding and chunks also grow with population, so re-check after growth.",
            budgetMs - server.p95Ms(), costPerUpdate, extra, perKingdom) + suffix;
    }

    /** Machine-level limits visible in the measurements: heap, CPU load, pathfinding share and provider concurrency. */
    static List<String> hardwareFindings(ServerCensus census, WorkBudget.Averages work, TickTimeSummary mod, double budgetMs) {
        List<String> findings = new ArrayList<>();
        if (census.heapMax() > 0 && census.heapUsed() > census.heapMax() * HEAP_PRESSURE)
            findings.add(String.format(Locale.ROOT, "heap is %.0f%% full; raise -Xmx or lower population", 100.0 * census.heapUsed() / census.heapMax()));
        if (census.processors() > 0 && census.systemLoad() > census.processors() * CPU_SATURATION)
            findings.add(String.format(Locale.ROOT, "CPU is saturated (load %.2f on %d cores); more cores or fewer other processes help more than settings",
                census.systemLoad(), census.processors()));
        if (work.pathfindMs() > budgetMs * PATHFINDING_SHARE)
            findings.add(String.format(Locale.ROOT, "path searches take %.2f ms per tick; lower pathfindsPerTick or keep work sites closer together", work.pathfindMs()));
        if (census.maxConcurrentRequests() > 0 && census.pendingRequests() > census.maxConcurrentRequests())
            findings.add(census.pendingRequests() + " Kings wait on " + census.maxConcurrentRequests()
                + " inference slots; a faster or additional provider endpoint (or a higher maxConcurrentRequests) shortens reviews");
        if (findings.isEmpty() && mod.samples() > 0 && census.processors() > 0)
            findings.add("no machine limit measured on " + census.processors() + " cores");
        return findings;
    }
}
