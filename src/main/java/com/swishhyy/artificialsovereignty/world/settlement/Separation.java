package com.swishhyy.artificialsovereignty.world.settlement;

import java.util.Collection;

/** Minimum distance between kingdom sites. Minecraft-free. */
public final class Separation {
    /** Where another kingdom is, or will found its claim if it is still scouting. */
    public record Site(String kingId, String dimension, int x, int z) {}

    private Separation() {}

    /**
     * Why (x, z) in the dimension is too close to one of the other sites, or null when it keeps at least
     * {@code minimum} blocks from all of them. Sites in other dimensions never conflict.
     */
    public static String problem(String dimension, int x, int z, Collection<Site> others, int minimum) {
        if (minimum <= 0) return null;
        for (Site other : others) {
            if (!other.dimension().equals(dimension)) continue;
            double distance = Math.hypot(other.x() - x, other.z() - z);
            if (distance < minimum)
                return String.format(java.util.Locale.ROOT, "%d blocks from %s at %d,%d; the server requires at least %d",
                    Math.round(distance), other.kingId(), other.x(), other.z(), minimum);
        }
        return null;
    }
}
