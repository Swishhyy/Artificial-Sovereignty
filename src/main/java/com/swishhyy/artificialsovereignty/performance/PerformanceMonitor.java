package com.swishhyy.artificialsovereignty.performance;

import java.util.Arrays;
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
    private static final double MILLIS_PER_SECOND = 1000.0;
    private static final double BYTES_PER_GIB = 1024.0 * 1024.0 * 1024.0;

    private final CitizenScheduler scheduler = new CitizenScheduler();
    private final AdaptiveThrottle throttle = new AdaptiveThrottle();
    private final long[] modTickNanos = new long[WINDOW_TICKS];
    private final int[] modTickUpdates = new int[WINDOW_TICKS];
    private int cursor;
    private PerformanceSettings settings;

    public PerformanceMonitor(PerformanceSettings settings) {
        this.settings = settings;
    }

    public PerformanceSettings settings() { return settings; }
    public CitizenScheduler scheduler() { return scheduler; }

    public void apply(PerformanceSettings updated) { settings = updated; }

    public void reset() {
        scheduler.clear();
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
        return tier.baseInterval(settings) * throttleMultiplier() * (hungry && tier != SimulationTier.UNLOADED ? HUNGRY_SLOWDOWN : 1);
    }

    public String report(long[] serverTickNanos, float tickRate, int pendingRequests, long heapUsed, long heapMax) {
        TickTimeSummary server = TickTimeSummary.of(serverTickNanos);
        TickTimeSummary mod = TickTimeSummary.of(modTickNanos);
        double updatesPerTick = averageUpdatesPerTick();
        double tps = server.averageMs() <= 0 ? tickRate : Math.min(tickRate, MILLIS_PER_SECOND / server.averageMs());
        Map<SimulationTier, Integer> tiers = scheduler.tierCounts();
        int awaiting = scheduler.tracked() - tiers.values().stream().mapToInt(Integer::intValue).sum();
        return String.format(Locale.ROOT, """
            Artificial Sovereignty performance:
            Server MSPT avg %.2f / p95 %.2f / peak %.2f ms over %d ticks; TPS ~%.1f (target %.1f)
            Mod tick time avg %.3f / p95 %.3f / peak %.3f ms; citizen updates per tick avg %.2f (budget %d)
            Citizens: near %d, far %d, unloaded %d, awaiting first update %d; throttle x%d
            Pending King requests: %d; heap %.2f / %.2f GiB
            Recommendation: %s""",
            server.averageMs(), server.p95Ms(), server.peakMs(), server.samples(), tps, tickRate,
            mod.averageMs(), mod.p95Ms(), mod.peakMs(), updatesPerTick, settings.citizenUpdatesPerTick(),
            tiers.get(SimulationTier.NEAR), tiers.get(SimulationTier.FAR), tiers.get(SimulationTier.UNLOADED), awaiting,
            throttleMultiplier(), pendingRequests, heapUsed / BYTES_PER_GIB, heapMax / BYTES_PER_GIB,
            recommend(server, mod, updatesPerTick, MILLIS_PER_SECOND / tickRate, throttleMultiplier()));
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
    static String recommend(TickTimeSummary server, TickTimeSummary mod, double updatesPerTick, double budgetMs, int throttle) {
        if (server.samples() == 0 || mod.samples() == 0) return "not enough samples yet; check again in a few seconds.";
        if (server.p95Ms() > budgetMs) {
            String share = String.format(Locale.ROOT, "the mod averages %.2f of %.2f ms", mod.averageMs(), server.averageMs());
            return "server ticks exceed the " + Math.round(budgetMs) + " ms budget at p95 (" + share
                + "). Lower citizenUpdatesPerTick or farIntervalTicks, cap population, or reduce view/simulation distance.";
        }
        if (throttle > 1)
            return "citizen updates are throttled x" + throttle + " because average MSPT crossed a threshold; growth will slow citizens further.";
        double headroom = (budgetMs - server.p95Ms()) * HEADROOM_SAFETY;
        if (updatesPerTick <= 0)
            return String.format(Locale.ROOT, "%.1f ms p95 headroom; no citizen updates measured yet, so no per-citizen cost estimate.", budgetMs - server.p95Ms());
        double costPerUpdate = mod.averageMs() / updatesPerTick;
        long extra = (long) Math.floor(headroom / costPerUpdate);
        return String.format(Locale.ROOT, "%.1f ms p95 headroom; at the measured ~%.3f ms per citizen update, about %d more updates per tick fit in half of it."
            + " Estimate only: villager AI, pathfinding and chunks also grow with population, so re-check after growth.",
            budgetMs - server.p95Ms(), costPerUpdate, extra);
    }
}
