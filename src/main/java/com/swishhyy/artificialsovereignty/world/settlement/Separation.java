package com.swishhyy.artificialsovereignty.world.settlement;

import java.util.Collection;

/** Minimum distance between kingdom sites. Minecraft-free. */
public final class Separation {
    /**
     * Where another kingdom is, or will found its claim if it is still scouting. {@code reach} is how far its square
     * claim (plus margin) extends from the centre; 0 while it has no claim yet.
     */
    public record Site(String kingId, String dimension, int x, int z, int reach) {
        public Site(String kingId, String dimension, int x, int z) {
            this(kingId, dimension, x, z, 0);
        }
    }

    private Separation() {}

    /**
     * Why (x, z) in the dimension is too close to one of the other sites, or null when it keeps at least
     * {@code minimum} blocks from all of them. Sites in other dimensions never conflict.
     */
    public static String problem(String dimension, int x, int z, Collection<Site> others, int minimum) {
        for (Site other : others) {
            if (!other.dimension().equals(dimension)) continue;
            double distance = Math.hypot(other.x() - x, other.z() - z);
            boolean crowded = minimum > 0 && distance < minimum;
            // Founding refuses any spot on or beside a claim, which is a square, not a circle.
            boolean onClaim = Math.max(Math.abs(other.x() - x), Math.abs(other.z() - z)) <= other.reach();
            if (crowded || onClaim) {
                // The nearest spot straight away from that kingdom that clears both rules, as a worked example.
                double dx = x - other.x(), dz = z - other.z();
                if (distance < 1) { dx = 1; dz = 0; distance = 0; }
                double length = Math.max(1, Math.hypot(dx, dz)), ux = dx / length, uz = dz / length;
                double away = Math.max(minimum + 4, (other.reach() + 4) / Math.max(Math.abs(ux), Math.abs(uz)));
                int sx = (int) Math.round(other.x() + ux * away), sz = (int) Math.round(other.z() + uz * away);
                String example = String.format(java.util.Locale.ROOT, " (for example %d,%d, if no other kingdom is near there)", sx, sz);
                // Rounded down so a site at 63.8 blocks never reads as meeting a 64-block rule.
                if (crowded) return String.format(java.util.Locale.ROOT, "%d blocks from %s at %d,%d; the server requires at least %d, so move %d more blocks away from it",
                    (int) Math.floor(distance), other.kingId(), other.x(), other.z(), minimum, (int) Math.ceil(minimum - distance)) + example;
                return String.format(java.util.Locale.ROOT, "on or beside the claim of %s, which reaches %d blocks out from %d,%d in each direction, so move away from it",
                    other.kingId(), other.reach(), other.x(), other.z()) + example;
            }
        }
        return null;
    }
}
