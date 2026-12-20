package com.swishhyy.artificialsovereignty.identity;

import com.swishhyy.artificialsovereignty.navigation.Place;
import java.util.Map;

/** Text a player sees on entering a kingdom's claim: the realm, then the district or named settlement around them. */
public final class SettlementLabels {
    /** A named place gives its settlement name to everything within this many blocks horizontally. */
    public static final int SETTLEMENT_RADIUS = 48;

    private SettlementLabels() {}

    /**
     * E.g. "Ashen Vale - Market Ward". Districts win over settlements; a settlement is the nearest named place in
     * the same dimension that has a settlement name. Only call for a position inside the kingdom's claim.
     */
    public static String label(String kingId, KingdomIdentity identity, Map<String, Place> places, String dimension, int x, int z) {
        if (identity == null) return kingId;
        String area = identity.districtAt(x, z);
        if (area == null) area = settlement(identity, places, dimension, x, z);
        return area == null ? identity.name : identity.name + " - " + area;
    }

    private static String settlement(KingdomIdentity identity, Map<String, Place> places, String dimension, int x, int z) {
        if (identity.settlementNames == null) return null;
        String best = null;
        long bestDistance = Long.MAX_VALUE;
        for (var entry : identity.settlementNames.entrySet()) {
            Place place = places.get(entry.getKey());
            if (place == null || !place.dimension().equals(dimension)) continue;
            long dx = place.x() - x, dz = place.z() - z, distance = dx * dx + dz * dz;
            if (distance <= (long) SETTLEMENT_RADIUS * SETTLEMENT_RADIUS && distance < bestDistance) {
                best = entry.getValue();
                bestDistance = distance;
            }
        }
        return best;
    }
}
