package com.swishhyy.artificialsovereignty.identity;

/** Opaque ARGB color arithmetic shared by skin generation; Minecraft-free so it can be tested. */
public final class Palette {
    /** Marks a kingdom without chosen colors in appearance data. */
    public static final int NO_COLOR = -1;
    private static final int OPAQUE = 0xff000000;

    private Palette() {}

    /** "#RRGGBB" to 0xRRGGBB. */
    public static int parseHex(String hex) {
        if (hex == null || !hex.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Not a #RRGGBB color: " + hex);
        return Integer.parseInt(hex.substring(1), 16);
    }

    /** Linear mix of two colors; weight 0 keeps {@code from}, 1 gives {@code to}. Result is opaque. */
    public static int blend(int from, int to, double weight) {
        double clamped = Math.max(0, Math.min(1, weight));
        return OPAQUE | mix(from >> 16, to >> 16, clamped) << 16 | mix(from >> 8, to >> 8, clamped) << 8 | mix(from, to, clamped);
    }

    /** Adds {@code delta} to every channel, clamped, keeping alpha. */
    public static int shade(int color, int delta) {
        return (color & OPAQUE) | channel((color >> 16) & 255, delta) << 16 | channel((color >> 8) & 255, delta) << 8 | channel(color & 255, delta);
    }

    /** Kingdom-tinted cloth: a per-citizen base pulled toward the kingdom color so members read as one group yet differ. */
    public static int clothing(int personalCloth, int kingdomColor, double kingdomWeight) {
        if (kingdomColor == NO_COLOR) return OPAQUE | personalCloth;
        return blend(personalCloth, kingdomColor, kingdomWeight);
    }

    private static int mix(int from, int to, double weight) {
        return (int) Math.round((from & 255) + ((to & 255) - (from & 255)) * weight);
    }

    private static int channel(int value, int delta) {
        return Math.max(0, Math.min(255, value + delta));
    }
}
