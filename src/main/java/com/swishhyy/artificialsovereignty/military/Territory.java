package com.swishhyy.artificialsovereignty.military;

/**
 * A kingdom's claim after accords: its own square minus areas it ceded, plus areas ceded to it.
 * Minecraft-free so the rule is unit-tested; the game feeds it the base claim result.
 */
public final class Territory {
    private Territory() {}

    public static boolean contains(Military military, boolean inBaseCircle, String dimension, int x, int z) {
        if (military == null) return inBaseCircle;
        for (Area area : military.annexed) if (area.contains(dimension, x, z)) return true;
        if (!inBaseCircle) return false;
        for (Area area : military.ceded) if (area.contains(dimension, x, z)) return false;
        return true;
    }
}
