package com.swishhyy.artificialsovereignty.client.map;

import com.swishhyy.artificialsovereignty.map.ClaimShape;
import com.swishhyy.artificialsovereignty.map.KingMarker;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * The claim circles the server last sent, shaped for chunk-based map overlays: a claimed chunk is filled in its
 * kingdom's colour, with a stronger edge where the neighbouring chunk belongs to someone else or no one.
 */
public final class ClaimMap {
    /** Fill and edge opacity (0-255) of a claimed chunk. */
    private static final int FILL_ALPHA = 0x38, EDGE_ALPHA = 0xC0;

    private static final boolean WORLD_MAP = FabricLoader.getInstance().isModLoaded("xaeroworldmap");
    private static final boolean MINIMAP = FabricLoader.getInstance().isModLoaded("xaerominimap");

    private static volatile List<ClaimShape> claims = List.of();
    private static volatile List<KingMarker> kings = List.of();
    private static volatile int revision;

    private ClaimMap() {}

    /** On the client thread: new claims from the server; the maps redraw the dimensions that changed. */
    public static void accept(String json) {
        List<ClaimShape> before = claims;
        claims = ClaimShape.decode(json);
        revision++;
        var changed = new java.util.HashSet<String>();
        for (ClaimShape claim : before) changed.add(claim.dimension());
        for (ClaimShape claim : claims) changed.add(claim.dimension());
        if (WORLD_MAP) XaeroWorldMapClaims.refresh(changed);
        if (MINIMAP) XaeroMinimapClaims.refresh();
    }

    /** On the client thread: where the Kings are now (operators only). */
    public static void acceptKings(String json) {
        kings = KingMarker.decode(json);
        if (MINIMAP) XaeroKingWaypoints.sync(kings);
    }

    public static void clear() {
        claims = List.of();
        kings = List.of();
        revision++;
        if (MINIMAP) XaeroKingWaypoints.forget();
    }

    /** Changes whenever the claims change, so maps redraw. */
    public static int revision() {
        return revision;
    }

    public static String dimension(ResourceKey<Level> level) {
        return level.identifier().toString();
    }

    public static ClaimShape at(ResourceKey<Level> level, int chunkX, int chunkZ) {
        String dimension = dimension(level);
        for (ClaimShape claim : claims) if (claim.coversChunk(dimension, chunkX, chunkZ)) return claim;
        return null;
    }

    public static boolean inRegion(ResourceKey<Level> level, int regionX, int regionZ) {
        String dimension = dimension(level);
        for (ClaimShape claim : claims) if (claim.touchesRegion(dimension, regionX, regionZ)) return true;
        return false;
    }

    /** Fills {@code out} (centre, north, east, south, west, in Xaero's 0xBBGGRRAA) and returns it, or null when unclaimed. */
    public static int[] colors(ResourceKey<Level> level, int chunkX, int chunkZ, int[] out) {
        ClaimShape claim = at(level, chunkX, chunkZ);
        if (claim == null) return null;
        // Xaero packs colours blue first: 0xBBGGRRAA (as its own claims overlay does).
        int rgb = claim.rgb();
        int bgr = (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16 & 0xFF);
        int fill = bgr << 8 | FILL_ALPHA, edge = bgr << 8 | EDGE_ALPHA;
        out[0] = fill;
        out[1] = at(level, chunkX, chunkZ - 1) == claim ? fill : edge;
        out[2] = at(level, chunkX + 1, chunkZ) == claim ? fill : edge;
        out[3] = at(level, chunkX, chunkZ + 1) == claim ? fill : edge;
        out[4] = at(level, chunkX - 1, chunkZ) == claim ? fill : edge;
        return out;
    }

    public static Component tooltip(ResourceKey<Level> level, int chunkX, int chunkZ) {
        ClaimShape claim = at(level, chunkX, chunkZ);
        return claim == null ? null : Component.literal("\u2691 " + claim.name()).withColor(claim.rgb() & 0xFFFFFF);
    }
}
