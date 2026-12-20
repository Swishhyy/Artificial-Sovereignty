package com.swishhyy.artificialsovereignty.identity;

import java.util.Map;

/**
 * Paint color for a worn armor piece, read from its item id the way a player tells materials apart, so citizen
 * skins can show armor the villager model cannot draw. Minecraft-free; the client passes the item path and dye.
 */
public final class ArmorColors {
    private static final Map<String, Integer> MATERIALS = Map.of(
        "chainmail_", 0xff6f747a, "iron_", 0xffc9ccd1, "golden_", 0xffe8c33d, "diamond_", 0xff4fd8cf,
        "netherite_", 0xff4a4346, "copper_", 0xffc06d43, "turtle_", 0xff47a33d);
    private static final String LEATHER = "leather_";
    /** No armor to paint; transparent, so even white-dyed leather (opaque white) stays distinct from it. */
    public static final int NONE = 0;

    private ArmorColors() {}

    /** Opaque ARGB color, or NONE for an empty slot or an item that is not recognisable armor. */
    public static int of(String itemPath, int leatherDye) {
        if (itemPath == null || itemPath.isEmpty()) return NONE;
        if (!armorPiece(itemPath)) return NONE;
        if (itemPath.startsWith(LEATHER)) return 0xff000000 | leatherDye;
        for (var material : MATERIALS.entrySet())
            if (itemPath.startsWith(material.getKey())) return material.getValue();
        return NONE;
    }

    private static boolean armorPiece(String path) {
        return path.endsWith("_helmet") || path.endsWith("_chestplate") || path.endsWith("_leggings") || path.endsWith("_boots");
    }
}
