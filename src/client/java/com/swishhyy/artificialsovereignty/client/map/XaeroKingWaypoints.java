package com.swishhyy.artificialsovereignty.client.map;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.map.KingMarker;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.set.WaypointSet;

import java.util.ArrayList;
import java.util.List;

/**
 * Kings as temporary waypoints in Xaero's Minimap (which its World Map also shows), so far-away Kings appear on
 * both maps. Temporary waypoints are never saved; ours are replaced on every update. Client thread only.
 */
final class XaeroKingWaypoints {
    private static final List<Waypoint> placed = new ArrayList<>();
    private static WaypointSet placedIn;
    private static List<KingMarker> shown = List.of();

    private XaeroKingWaypoints() {}

    static void sync(List<KingMarker> kings) {
        try {
            var session = BuiltInHudModules.MINIMAP.getCurrentSession();
            var world = session == null || session.getWorldManager() == null ? null : session.getWorldManager().getCurrentWorld();
            WaypointSet set = world == null ? null : world.getCurrentWaypointSet();
            if (set == placedIn && kings.equals(shown)) return;
            forget();
            if (set == null || world.getDimId() == null) return;
            String dimension = world.getDimId().identifier().toString();
            for (KingMarker king : kings) {
                if (!king.dimension().equals(dimension)) continue;
                boolean yKnown = king.y() != KingMarker.UNKNOWN_Y;
                Waypoint waypoint = new Waypoint(king.x(), yKnown ? king.y() : 64, king.z(), "\u2654 " + king.name(), "K",
                    nearestColor(king.rgb()), 0, true, yKnown);
                set.add(waypoint);
                placed.add(waypoint);
            }
            placedIn = set;
            shown = kings;
        } catch (RuntimeException | LinkageError changedXaero) {
            ArtificialSovereignty.LOGGER.warn("Could not show Kings on Xaero's Minimap: {}", changedXaero.toString());
        }
    }

    static void forget() {
        try {
            if (placedIn != null) placedIn.removeAll(placed);
        } catch (RuntimeException | LinkageError changedXaero) {
            ArtificialSovereignty.LOGGER.warn("Could not remove King waypoints from Xaero's Minimap: {}", changedXaero.toString());
        }
        placed.clear();
        placedIn = null;
        shown = List.of();
    }

    /** Xaero waypoints take one of its fixed colours; the closest one to the kingdom's. */
    private static int nearestColor(int rgb) {
        WaypointColor[] colors = WaypointColor.values();
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < colors.length; i++) {
            int hex = colors[i].getHex();
            long dr = (hex >> 16 & 0xFF) - (rgb >> 16 & 0xFF), dg = (hex >> 8 & 0xFF) - (rgb >> 8 & 0xFF), db = (hex & 0xFF) - (rgb & 0xFF);
            long distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }
}
