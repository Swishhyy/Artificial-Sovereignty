package com.swishhyy.artificialsovereignty.identity;

import java.util.List;
import java.util.Map;

/**
 * The banner a kingdom flies: the King's own design once it chooses one, otherwise one drawn from its colours (base in
 * the primary colour, border and diamond in the secondary), so every kingdom can mark its land from the start.
 * Minecraft-free.
 */
public final class KingdomBanner {
    /** Key in a King's startingItems that sets how many kingdom banners it spawns with; absent means DEFAULT_COUNT. */
    public static final String STARTING_ITEM = "kingdom_banner";
    public static final int DEFAULT_COUNT = 16;
    /** Vanilla dye colours as banners show them, for picking the dye closest to a kingdom colour. */
    private static final Map<String, Integer> DYE_RGB = Map.ofEntries(
        Map.entry("white", 0xF9FFFE), Map.entry("orange", 0xF9801D), Map.entry("magenta", 0xC74EBD),
        Map.entry("light_blue", 0x3AB3DA), Map.entry("yellow", 0xFED83D), Map.entry("lime", 0x80C71F),
        Map.entry("pink", 0xF38BAA), Map.entry("gray", 0x474F52), Map.entry("light_gray", 0x9D9D97),
        Map.entry("cyan", 0x169C9C), Map.entry("purple", 0x8932B8), Map.entry("blue", 0x3C44AA),
        Map.entry("brown", 0x835432), Map.entry("green", 0x5E7C16), Map.entry("red", 0xB02E26), Map.entry("black", 0x1D1D21));

    private KingdomBanner() {}

    public static BannerDesign of(String kingId, KingdomIdentity identity) {
        if (identity != null && identity.banner != null) return identity.banner;
        return fromColors(colour(kingId, identity, 0), colour(kingId, identity, 1));
    }

    /** The design drawn from the kingdom's colours, whether or not the King has chosen its own. */
    public static BannerDesign fromColors(String kingId, KingdomIdentity identity) {
        return fromColors(colour(kingId, identity, 0), colour(kingId, identity, 1));
    }

    static BannerDesign fromColors(int primary, int secondary) {
        String base = nearestDye(primary);
        String mark = nearestDye(secondary);
        if (mark.equals(base)) mark = base.equals("white") ? "black" : "white";
        return new BannerDesign(base, List.of(new BannerDesign.Layer("border", mark), new BannerDesign.Layer("rhombus", mark)));
    }

    /** A distinct primary/secondary pair of dye colours for a kingdom that named none, stable for its King id. */
    public static String[] defaultColors(String kingId) {
        var dyes = new java.util.ArrayList<>(new java.util.TreeMap<>(DYE_RGB).values());
        int first = Math.floorMod(kingId.hashCode(), dyes.size());
        int second = (first + dyes.size() / 2) % dyes.size();
        return new String[]{String.format(java.util.Locale.ROOT, "#%06X", dyes.get(first)), String.format(java.util.Locale.ROOT, "#%06X", dyes.get(second))};
    }

    /** "#RRGGBB" for "#RRGGBB", "RRGGBB" or a dye name like "light_blue" / "light blue"; null otherwise. */
    public static String hex(String colour) {
        if (colour.strip().matches("#[0-9a-fA-F]{6}")) return colour.strip();
        String text = colour.strip().toLowerCase(java.util.Locale.ROOT);
        if (text.matches("[0-9a-f]{6}")) return "#" + text.toUpperCase(java.util.Locale.ROOT);
        Integer rgb = DYE_RGB.get(text.replace(' ', '_'));
        return rgb == null ? null : String.format(java.util.Locale.ROOT, "#%06X", rgb);
    }

    static String nearestDye(int rgb) {
        String best = "white";
        long bestDistance = Long.MAX_VALUE;
        for (String dye : BannerDesign.DYES) {
            int other = DYE_RGB.get(dye);
            long distance = square((rgb >> 16 & 0xFF) - (other >> 16 & 0xFF)) + square((rgb >> 8 & 0xFF) - (other >> 8 & 0xFF))
                + square((rgb & 0xFF) - (other & 0xFF));
            if (distance < bestDistance) {
                bestDistance = distance;
                best = dye;
            }
        }
        return best;
    }

    private static int colour(String kingId, KingdomIdentity identity, int index) {
        int chosen = identity == null ? Palette.NO_COLOR : index == 0 ? identity.primaryRgb() : identity.secondaryRgb();
        return chosen == Palette.NO_COLOR ? Palette.factionDefault(kingId, index) : chosen;
    }

    private static long square(int value) {
        return (long) value * value;
    }
}
