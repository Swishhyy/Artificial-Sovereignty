package com.swishhyy.artificialsovereignty.performance;

/**
 * Per-tick counts of the expensive world work citizens cause: path searches, block positions scanned
 * and block changes. Counted only while a citizen step runs (mixins report every such call, whatever
 * primitive made it). When a budget is spent the remaining due citizens wait for the next tick; a
 * step already running is never cut short, so one step may overshoot. Server thread only.
 */
public final class WorkBudget {
    /** The server's shared budget, fed by the mixins. */
    public static final WorkBudget CITIZEN_WORK = new WorkBudget();
    static final int WINDOW_TICKS = PerformanceMonitor.WINDOW_TICKS;

    /** The thread running the current step; other threads (world generation, the client) are never counted. */
    private volatile Thread stepThread;
    private int pathfinds;
    private long pathfindNanos;
    private long scanned;
    private int placements;
    private int deferred;
    private final int[] pathfindWindow = new int[WINDOW_TICKS];
    private final long[] pathfindNanosWindow = new long[WINDOW_TICKS];
    private final long[] scanWindow = new long[WINDOW_TICKS];
    private final int[] placementWindow = new int[WINDOW_TICKS];
    private final int[] deferredWindow = new int[WINDOW_TICKS];
    private int cursor;
    private int ticks;

    /** Closes the previous tick's counts into the measurement window and starts a new tick. */
    public void beginTick() {
        pathfindWindow[cursor] = pathfinds;
        pathfindNanosWindow[cursor] = pathfindNanos;
        scanWindow[cursor] = scanned;
        placementWindow[cursor] = placements;
        deferredWindow[cursor] = deferred;
        cursor = (cursor + 1) % WINDOW_TICKS;
        ticks = Math.min(WINDOW_TICKS, ticks + 1);
        pathfinds = 0;
        pathfindNanos = 0;
        scanned = 0;
        placements = 0;
        deferred = 0;
    }

    /** Runs one citizen step with its world work counted. */
    public void step(Runnable step) {
        boolean outer = stepThread == null;
        stepThread = Thread.currentThread();
        try {
            step.run();
        } finally {
            if (outer) stepThread = null;
        }
    }

    public boolean counting() { return stepThread == Thread.currentThread(); }

    public void recordPathfind(long nanos) {
        if (!counting()) return;
        pathfinds++;
        pathfindNanos += Math.max(0, nanos);
    }

    public void recordScan(long positions) {
        if (counting()) scanned += Math.max(0, positions);
    }

    public void recordPlacement() {
        if (counting()) placements++;
    }

    public void recordDeferred(int citizens) {
        deferred += Math.max(0, citizens);
    }

    /** Which budget is spent this tick, or null when citizens may keep stepping. */
    public String exhausted(PerformanceSettings settings) {
        if (pathfinds >= settings.pathfindsPerTick()) return "pathfinding";
        if (scanned >= settings.blockScansPerTick()) return "block scans";
        if (placements >= settings.blockPlacementsPerTick()) return "block changes";
        return null;
    }

    /** Averages per tick over the measurement window. */
    public record Averages(double pathfinds, double pathfindMs, double scanned, double placements, double deferred) {}

    public Averages averages() {
        if (ticks == 0) return new Averages(0, 0, 0, 0, 0);
        long paths = 0, nanos = 0, scans = 0, changes = 0, waits = 0;
        for (int i = 0; i < WINDOW_TICKS; i++) {
            paths += pathfindWindow[i];
            nanos += pathfindNanosWindow[i];
            scans += scanWindow[i];
            changes += placementWindow[i];
            waits += deferredWindow[i];
        }
        return new Averages((double) paths / ticks, nanos / 1_000_000.0 / ticks, (double) scans / ticks,
            (double) changes / ticks, (double) waits / ticks);
    }

    public void reset() {
        java.util.Arrays.fill(pathfindWindow, 0);
        java.util.Arrays.fill(pathfindNanosWindow, 0);
        java.util.Arrays.fill(scanWindow, 0);
        java.util.Arrays.fill(placementWindow, 0);
        java.util.Arrays.fill(deferredWindow, 0);
        cursor = ticks = 0;
        pathfinds = placements = deferred = 0;
        pathfindNanos = scanned = 0;
        stepThread = null;
    }
}
