package com.swishhyy.artificialsovereignty.military;

import com.swishhyy.artificialsovereignty.navigation.Point;
import java.util.ArrayList;
import java.util.List;

/** A closed patrol loop of 2-16 surface columns whose legs, including the closing one, are walkable hops. */
public final class PatrolRoute {
    public static final int MIN_WAYPOINTS = 2;
    public static final int MAX_WAYPOINTS = 16;
    /** Longest leg between consecutive waypoints; vanilla pathfinding is local, longer trips use travel. */
    public static final int MAX_LEG = 64;
    private static final int MAX_COORDINATE = 30_000_000;

    private PatrolRoute() {}

    /** Parses "x,z;x,z;..." into waypoints. */
    public static List<Point> parse(String route) {
        if (route == null || route.isBlank()) throw new IllegalArgumentException("route must be x,z;x,z;...");
        String[] stops = route.split(";", -1);
        checkCount(stops.length);
        List<Point> points = new ArrayList<>();
        for (String stop : stops) {
            String[] parts = stop.split(",", -1);
            if (parts.length != 2) throw new IllegalArgumentException("route waypoint must be x,z: " + stop.strip());
            points.add(new Point(coordinate(parts[0]), coordinate(parts[1])));
        }
        return validate(points);
    }

    /** Parses "a,b,c" into place names; the caller resolves them to positions. */
    public static List<String> placeNames(String places) {
        if (places == null || places.isBlank()) throw new IllegalArgumentException("places must be name,name,...");
        List<String> names = new ArrayList<>();
        for (String name : places.split(",", -1)) {
            String trimmed = name.strip();
            if (trimmed.isEmpty() || trimmed.length() > 32) throw new IllegalArgumentException("places has an empty or over-long name");
            names.add(trimmed);
        }
        checkCount(names.size());
        return names;
    }

    /** Checks waypoint count and that every leg of the loop is at most {@link #MAX_LEG} blocks. */
    public static List<Point> validate(List<Point> points) {
        checkCount(points.size());
        for (int i = 0; i < points.size(); i++) {
            Point from = points.get(i);
            Point to = points.get((i + 1) % points.size());
            if (from.distanceTo(to) > MAX_LEG)
                throw new IllegalArgumentException("route leg " + from.x() + "," + from.z() + " -> " + to.x() + "," + to.z()
                    + " is longer than " + MAX_LEG + " blocks; add waypoints");
        }
        return List.copyOf(points);
    }

    private static void checkCount(int count) {
        if (count < MIN_WAYPOINTS || count > MAX_WAYPOINTS)
            throw new IllegalArgumentException("route needs " + MIN_WAYPOINTS + "-" + MAX_WAYPOINTS + " waypoints");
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
