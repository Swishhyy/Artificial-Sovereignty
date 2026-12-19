package com.swishhyy.artificialsovereignty.navigation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Geometry for long journeys made of short vanilla-pathfinding hops. */
public final class WaypointPlanner {
    /** Hop lengths tried from longest; all stay well inside a villager's pathfinding range. */
    static final int[] STEP_LENGTHS = {24, 16, 8};
    /** Heading offsets tried in turn when the citizen stops making progress. */
    static final int[] HEADING_OFFSETS_DEGREES = {0, 40, -40, 80, -80, 120, -120};
    public static final int SPIRAL_SPACING = 16;

    private WaypointPlanner() {}

    public static int headingCount() {
        return HEADING_OFFSETS_DEGREES.length;
    }

    /** Candidate next waypoints, most preferred first. The goal itself is included when within a hop. */
    public static List<Point> candidates(Point from, Point goal, int heading) {
        double distance = from.distanceTo(goal);
        if (distance < 1) return List.of(goal);
        int offset = HEADING_OFFSETS_DEGREES[Math.floorMod(heading, HEADING_OFFSETS_DEGREES.length)];
        double angle = Math.atan2(goal.z() - from.z(), goal.x() - from.x()) + Math.toRadians(offset);
        Set<Point> result = new LinkedHashSet<>();
        for (int step : STEP_LENGTHS) {
            if (offset == 0 && distance <= step) result.add(goal);
            double length = offset == 0 ? Math.min(step, distance) : step;
            result.add(new Point(from.x() + (int) Math.round(Math.cos(angle) * length),
                from.z() + (int) Math.round(Math.sin(angle) * length)));
        }
        return List.copyOf(result);
    }

    /** One leg toward a compass direction (north is -z). */
    public static List<Point> directionRoute(Point start, String direction, int distance) {
        int dx = 0, dz = 0;
        String name = direction.toLowerCase(Locale.ROOT);
        if (name.contains("north")) dz = -1;
        if (name.contains("south")) dz = 1;
        if (name.contains("east")) dx = 1;
        if (name.contains("west")) dx = -1;
        if ((dx == 0 && dz == 0) || !name.matches("(north|south)?(east|west)?"))
            throw new IllegalArgumentException("Unknown direction " + direction);
        double scale = distance / Math.hypot(dx, dz);
        return List.of(new Point(start.x() + (int) Math.round(dx * scale), start.z() + (int) Math.round(dz * scale)));
    }

    /** Corners of a square spiral around the start whose total walked length is the distance. */
    public static List<Point> spiralRoute(Point start, int distance, int spacing) {
        int[][] directions = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        List<Point> route = new ArrayList<>();
        int x = start.x(), z = start.z(), walked = 0;
        for (int leg = 0; walked < distance; leg++) {
            int length = Math.min(spacing * (leg / 2 + 1), distance - walked);
            x += directions[leg % 4][0] * length;
            z += directions[leg % 4][1] * length;
            walked += length;
            route.add(new Point(x, z));
        }
        return route;
    }

    /** Whether walking to the refuge moves the actor away from the threat rather than past it. */
    public static boolean leadsAway(Point actor, Point threat, Point refuge) {
        return (refuge.x() - actor.x()) * (actor.x() - threat.x()) + (refuge.z() - actor.z()) * (actor.z() - threat.z()) > 0;
    }
}
