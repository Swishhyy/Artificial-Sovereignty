package com.swishhyy.artificialsovereignty.construction;

import java.util.List;

/**
 * A named rectangle of the settlement plan, inclusive of both corners. Kinds: district and lot are
 * build areas a project may name as its zone; road keeps out every project except path projects;
 * no_build keeps out every project. The purpose is the King's own label.
 */
public record Zone(String kind, int minX, int minZ, int maxX, int maxZ, String purpose) {
    public static final List<String> KINDS = List.of("district", "lot", "road", "no_build");
    public static final int MAX_SIDE = 256;

    public Zone {
        if (!KINDS.contains(kind)) throw new IllegalArgumentException("zone kind must be one of " + KINDS);
        if (minX > maxX || minZ > maxZ) throw new IllegalArgumentException("zone corners are reversed");
        if (maxX - minX >= MAX_SIDE || maxZ - minZ >= MAX_SIDE) throw new IllegalArgumentException("zone sides are at most " + MAX_SIDE + " blocks");
    }

    public static Zone between(String kind, int x1, int z1, int x2, int z2, String purpose) {
        return new Zone(kind, Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2), purpose);
    }

    public boolean contains(int x, int z) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    public String summary(String name) {
        return name + " " + kind + " " + minX + "," + minZ + ".." + maxX + "," + maxZ + (purpose == null ? "" : " (" + purpose + ")");
    }
}
