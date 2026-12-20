package com.swishhyy.artificialsovereignty.identity;

/** Opaque ARGB color arithmetic shared by skin generation; Minecraft-free so it can be tested. */
public final class Palette {
    /** Marks a kingdom without chosen colors in appearance data. */
    public static final int NO_COLOR = -1;
    private static final int OPAQUE = 0xff000000;

    /** Strong, well separated colour pairs; a kingdom without chosen colours gets one from its id. */
    private static final int[][] FACTION_DEFAULTS = {
        {0x2f5fb3, 0xe8c547}, {0xb3302f, 0xf2e6c9}, {0x2f8f4e, 0xd9a93a}, {0x7a3fa3, 0xe0e0e0},
        {0xd9822b, 0x2b3a55}, {0x2a9d9d, 0xf2d0a4}, {0x404040, 0xd94a4a}, {0xc94f8c, 0x2f2f2f}};

    private Palette() {}

    /** This kingdom's default primary (index 0) or secondary (index 1) colour, stable for its id. */
    public static int factionDefault(String kingId, int index) {
        return FACTION_DEFAULTS[Math.floorMod(kingId.hashCode(), FACTION_DEFAULTS.length)][index];
    }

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
