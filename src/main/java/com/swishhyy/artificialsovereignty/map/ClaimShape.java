package com.swishhyy.artificialsovereignty.map;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.swishhyy.artificialsovereignty.governance.Government;

import java.util.List;

/**
 * A kingdom's claim circle as map mods draw it: realm name, colour (0xRRGGBB), dimension, centre and radius in
 * blocks. Public facts any visitor can see in game, so it is sent to every player. Minecraft-free.
 */
public record ClaimShape(String id, String name, int rgb, String dimension, int x, int z, int radius) {
    private static final Gson GSON = new Gson();
    /** Most claims one map packet carries. */
    public static final int MAX_CLAIMS = 256;

    /** True when the centre of chunk cx,cz lies in this claim (in its dimension). */
    public boolean coversChunk(String level, int chunkX, int chunkZ) {
        return dimension.equals(level) && Government.contains(x, z, (chunkX << 4) + 8, (chunkZ << 4) + 8, radius);
    }

    /** True when the claim's bounding square touches the 32x32-chunk region rx,rz. */
    public boolean touchesRegion(String level, int regionX, int regionZ) {
        if (!dimension.equals(level)) return false;
        int minX = regionX << 9, minZ = regionZ << 9;
        return x + radius >= minX && x - radius < minX + 512 && z + radius >= minZ && z - radius < minZ + 512;
    }

    public static String encode(List<ClaimShape> claims) {
        return GSON.toJson(claims.size() > MAX_CLAIMS ? claims.subList(0, MAX_CLAIMS) : claims);
    }

    /** The claims in a map packet; an unreadable packet means no claims. */
    public static List<ClaimShape> decode(String json) {
        try {
            List<ClaimShape> claims = GSON.fromJson(json, new TypeToken<List<ClaimShape>>() {}.getType());
            return claims == null ? List.of() : claims.stream().filter(c -> c != null && c.id() != null && c.dimension() != null).limit(MAX_CLAIMS).toList();
        } catch (RuntimeException unreadable) {
            return List.of();
        }
    }
}
