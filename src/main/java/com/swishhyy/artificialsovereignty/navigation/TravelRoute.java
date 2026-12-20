package com.swishhyy.artificialsovereignty.navigation;

import java.util.ArrayList;
import java.util.List;

/**
 * Multi-stage travel routes: "x,z;x,z;..." stops, chained into legs no longer than one journey hop
 * series can cover, and bounded in total length.
 */
public final class TravelRoute {
    public static final int MAX_STOPS = 16;
    /** Longest single leg; longer stretches are split into chained legs. */
    public static final int MAX_LEG = 512;
    /** Longest whole route, start to last stop. */
    public static final int MAX_TOTAL = 2048;
    private static final int MAX_COORDINATE = 30_000_000;

    private TravelRoute() {}

    /** Parses "x,z;x,z;..." into 1-16 stops. */
    public static List<Point> parse(String route) {
        if (route == null || route.isBlank()) throw new IllegalArgumentException("route must be x,z;x,z;...");
        String[] stops = route.split(";", -1);
        if (stops.length > MAX_STOPS) throw new IllegalArgumentException("route has more than " + MAX_STOPS + " stops");
        List<Point> points = new ArrayList<>();
        for (String stop : stops) {
            String[] parts = stop.split(",", -1);
            if (parts.length != 2) throw new IllegalArgumentException("route stop must be x,z: " + stop.strip());
            points.add(new Point(coordinate(parts[0]), coordinate(parts[1])));
        }
        return points;
    }

    /**
     * Legs from the start through every stop, with intermediate legs inserted so none is longer than
     * {@link #MAX_LEG}. Rejects routes longer than {@link #MAX_TOTAL} in total.
     */
    public static List<Point> chain(Point start, List<Point> stops) {
        if (stops.isEmpty() || stops.size() > MAX_STOPS) throw new IllegalArgumentException("route needs 1-" + MAX_STOPS + " stops");
        List<Point> legs = new ArrayList<>();
        Point from = start;
        double total = 0;
        for (Point stop : stops) {
            double length = from.distanceTo(stop);
            total += length;
            int pieces = (int) Math.ceil(length / MAX_LEG);
            for (int piece = 1; piece < pieces; piece++)
                legs.add(new Point(from.x() + (int) Math.round((stop.x() - from.x()) * (double) piece / pieces),
                    from.z() + (int) Math.round((stop.z() - from.z()) * (double) piece / pieces)));
            legs.add(stop);
            from = stop;
        }
        if (total > MAX_TOTAL) throw new IllegalArgumentException("route is " + (int) total + " blocks; at most " + MAX_TOTAL);
        return List.copyOf(legs);
    }

    /** Total walking length of the legs from the start. */
    public static double length(Point start, List<Point> legs) {
        double total = 0;
        Point from = start;
        for (Point leg : legs) {
            total += from.distanceTo(leg);
            from = leg;
        }
        return total;
    }

    private static int coordinate(String text) {
        int value;
        try {
            value = Integer.parseInt(text.strip());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("route coordinate is not a whole number: " + text.strip());
        }
        if (Math.abs(value) > MAX_COORDINATE) throw new IllegalArgumentException("route coordinate out of the world");
        return value;
    }
}
