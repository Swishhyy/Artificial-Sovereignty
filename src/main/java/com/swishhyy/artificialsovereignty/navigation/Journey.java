package com.swishhyy.artificialsovereignty.navigation;

import java.util.List;

/**
 * Progress through a route of legs for one citizen. Detects stalls: after {@link #STALL_LIMIT}
 * attempts without getting closer to the leg goal it turns to the next alternative heading, and is
 * exhausted once every heading failed without progress.
 */
public final class Journey {
    public static final int STALL_LIMIT = 8;
    public static final double MIN_PROGRESS = 1.0;

    public enum Progress { ADVANCED, STALLED, TURNED }

    private final Point origin;
    private final List<Point> route;
    private final int timeoutAttempts;
    private int leg;
    private int turns;
    private int stalled;
    private int elapsed;
    private double best = Double.MAX_VALUE;
    private Point waypoint;
    private int discoveries;

    public Journey(Point origin, List<Point> route, int timeoutAttempts) {
        if (route.isEmpty()) throw new IllegalArgumentException("Empty route");
        this.origin = origin;
        this.route = List.copyOf(route);
        this.timeoutAttempts = timeoutAttempts;
    }

    /** Where the journey started. */
    public Point origin() {
        return origin;
    }

    /** The last stop of the route. */
    public Point destination() {
        return route.get(route.size() - 1);
    }

    /** True once every leg has been reached. */
    public boolean complete() {
        return leg >= route.size();
    }

    public Point goal() {
        return route.get(leg);
    }

    public boolean onLastLeg() {
        return leg == route.size() - 1;
    }

    /** Heading index for {@link WaypointPlanner#candidates}; non-zero only while detouring. */
    public int heading() {
        return turns;
    }

    public Point waypoint() {
        return waypoint;
    }

    public void setWaypoint(Point waypoint) {
        this.waypoint = waypoint;
    }

    public void waypointReached() {
        waypoint = null;
    }

    /** Call once per attempt with the horizontal distance to the leg goal. */
    public Progress recordDistance(double distance) {
        elapsed++;
        if (distance < best - MIN_PROGRESS) {
            best = distance;
            stalled = 0;
            turns = 0;
            return Progress.ADVANCED;
        }
        if (++stalled < STALL_LIMIT) return Progress.STALLED;
        turn();
        return Progress.TURNED;
    }

    /** Try the next alternative heading, e.g. when no candidate waypoint is usable. */
    public void turn() {
        stalled = 0;
        turns++;
        waypoint = null;
    }

    public boolean exhausted() {
        return turns >= WaypointPlanner.headingCount();
    }

    public boolean timedOut() {
        return elapsed > timeoutAttempts;
    }

    /** Moves to the next leg; returns true when the whole route is complete. */
    public boolean finishLeg() {
        leg++;
        turns = 0;
        stalled = 0;
        best = Double.MAX_VALUE;
        waypoint = null;
        return leg >= route.size();
    }

    public void addDiscoveries(int count) {
        discoveries += count;
    }

    public int discoveries() {
        return discoveries;
    }
}
