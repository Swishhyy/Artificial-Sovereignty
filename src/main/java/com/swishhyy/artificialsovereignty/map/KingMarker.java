package com.swishhyy.artificialsovereignty.map;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.util.List;

/**
 * Where a King is, for map mods: name, kingdom colour (0xRRGGBB), dimension and block position. y is
 * {@link #UNKNOWN_Y} when the King is unloaded and only his column is remembered. Sent to operators only,
 * since it reveals Kings anywhere in the world. Minecraft-free.
 */
public record KingMarker(String id, String name, int rgb, String dimension, int x, int y, int z) {
    public static final int UNKNOWN_Y = Integer.MIN_VALUE;
    private static final Gson GSON = new Gson();

    public static String encode(List<KingMarker> kings) {
        return GSON.toJson(kings.size() > ClaimShape.MAX_CLAIMS ? kings.subList(0, ClaimShape.MAX_CLAIMS) : kings);
    }

    /** The Kings in a map packet; an unreadable packet means none. */
    public static List<KingMarker> decode(String json) {
        try {
            List<KingMarker> kings = GSON.fromJson(json, new TypeToken<List<KingMarker>>() {}.getType());
            return kings == null ? List.of() : kings.stream().filter(k -> k != null && k.id() != null && k.dimension() != null)
                .limit(ClaimShape.MAX_CLAIMS).toList();
        } catch (RuntimeException unreadable) {
            return List.of();
        }
    }
}
