package com.swishhyy.artificialsovereignty.world.dimensions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * A kingdom's bounded record of portals its own citizens lit, found beside them or travelled through.
 * Free of Minecraft classes so the bookkeeping stays unit-testable.
 */
public final class PortalMemory {
    public static final int MAX_PORTALS = 32;
    /** Sightings this close (per axis, same dimension) are the same portal; one frame spans at most 23 blocks. */
    public static final int SAME_PORTAL_DISTANCE = 8;
    public static final int MAX_DIMENSION_LENGTH = 64;
    public static final int MAX_HORIZONTAL = 30_000_000;
    public static final int MAX_VERTICAL = 4096;
    /** Freshest portals shown to the King; with vanilla dimension names this fits the 800-character section. */
    public static final int RENDERED_PORTALS = 10;
    private static final Pattern DIMENSION = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private List<KnownPortal> portals = new ArrayList<>();

    public List<KnownPortal> portals() {
        return Collections.unmodifiableList(list());
    }

    /** Records a portal block a citizen saw or lit, without claiming to know where it leads. */
    public KnownPortal sighted(String dimension, int x, int y, int z, long day) {
        validate(dimension, x, y, z);
        for (KnownPortal portal : list()) {
            if (portal.near(dimension, x, y, z, SAME_PORTAL_DISTANCE)) {
                portal.see(x, y, z, day);
                return portal;
            }
        }
        if (list().size() >= MAX_PORTALS)
            list().remove(list().stream().min(Comparator.<KnownPortal>comparingLong(p -> p.lastSeenDay)
                .thenComparingInt(p -> p.uses)).orElseThrow());
        KnownPortal portal = new KnownPortal(dimension, x, y, z, day);
        list().add(portal);
        return portal;
    }

    /** Records an actual trip through the portal at this position: it now leads to the arrival dimension. */
    public KnownPortal entered(String dimension, int x, int y, int z, String destination, long day) {
        KnownPortal entry = arrivalSide(dimension, x, y, z, destination, day);
        entry.uses++;
        return entry;
    }

    /** Records the portal a traveller came out of; it leads back to the dimension it came from. */
    public KnownPortal exited(String dimension, int x, int y, int z, String origin, long day) {
        return arrivalSide(dimension, x, y, z, origin, day);
    }

    private KnownPortal arrivalSide(String dimension, int x, int y, int z, String destination, long day) {
        validate(destination, x, y, z);
        if (destination.equals(dimension)) throw new IllegalArgumentException("A portal trip must change dimension");
        KnownPortal portal = sighted(dimension, x, y, z, day);
        portal.destination = destination;
        return portal;
    }

    /** Forgets portals at a loaded position that no longer holds one. Returns how many were removed. */
    public int forget(String dimension, int x, int y, int z) {
        validate(dimension, x, y, z);
        int before = list().size();
        list().removeIf(portal -> portal.near(dimension, x, y, z, SAME_PORTAL_DISTANCE));
        return before - list().size();
    }

    /** Compact text for the King, most recently seen first. */
    public String render(long today) {
        StringBuilder text = new StringBuilder();
        list().stream().sorted(Comparator.<KnownPortal>comparingLong(p -> p.lastSeenDay).reversed()).limit(RENDERED_PORTALS).forEach(p ->
            text.append(p.kind == null || p.kind.equals("minecraft:nether_portal") ? "" : shortName(p.kind) + " ")
                .append(shortName(p.dimension)).append(' ').append(p.x).append(',').append(p.y).append(',').append(p.z)
                .append(" -> ").append(p.destination == null ? "untraversed" : shortName(p.destination))
                .append(p.uses == 0 ? "" : ", used " + p.uses + "x")
                .append(", seen ").append(today - p.lastSeenDay).append("d ago; "));
        return text.toString().strip();
    }

    public static void validate(String dimension, int x, int y, int z) {
        if (dimension == null || dimension.length() > MAX_DIMENSION_LENGTH || !DIMENSION.matcher(dimension).matches())
            throw new IllegalArgumentException("Invalid dimension id " + dimension);
        if (Math.abs(x) > MAX_HORIZONTAL || Math.abs(z) > MAX_HORIZONTAL || Math.abs(y) > MAX_VERTICAL)
            throw new IllegalArgumentException("Portal position out of world bounds");
    }

    private static String shortName(String dimension) {
        return dimension.startsWith("minecraft:") ? dimension.substring("minecraft:".length()) : dimension;
    }

    /** Saves written before any portal was recorded can hold a null list. */
    private List<KnownPortal> list() {
        if (portals == null) portals = new ArrayList<>();
        return portals;
    }
}
