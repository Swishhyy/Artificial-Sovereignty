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
            if (distance < minimum) {
                // The nearest spot straight away from that kingdom that keeps the distance, as a worked example.
                double away = minimum + 4, dx = x - other.x(), dz = z - other.z();
                if (distance < 1) { dx = 1; dz = 0; distance = 0; }
                double length = Math.max(1, Math.hypot(dx, dz));
                int sx = (int) Math.round(other.x() + dx / length * away), sz = (int) Math.round(other.z() + dz / length * away);
                // Rounded down so a site at 63.8 blocks never reads as meeting a 64-block rule.
                return String.format(java.util.Locale.ROOT, "%d blocks from %s at %d,%d; the server requires at least %d, so move %d more blocks away from it (for example %d,%d, if no other kingdom is near there)",
                    (int) Math.floor(distance), other.kingId(), other.x(), other.z(), minimum, (int) Math.ceil(minimum - distance), sx, sz);
            }
        }
        return null;
    }
}
