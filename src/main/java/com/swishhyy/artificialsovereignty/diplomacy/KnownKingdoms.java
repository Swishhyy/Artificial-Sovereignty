package com.swishhyy.artificialsovereignty.diplomacy;

import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.navigation.Feature;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Which other kingdoms a King legitimately knows of: ones it met, corresponded with, made treaties
 * or war with, named in its relationships, or whose claim its people saw. Locations come only from
 * sightings; standing offers only from kingdoms it knows.
 */
public final class KnownKingdoms {
    private KnownKingdoms() {}

    public static boolean knows(String self, KingdomState state, String other) {
        if (other.equals(self)) return false;
        if (state.relations != null && state.relations.foreign != null && state.relations.foreign.contacts.containsKey(other)) return true;
        if (state.government.relationships.containsKey("king:" + other)) return true;
        if (state.military != null && state.military.wars.containsKey(other)) return true;
        for (Treaty treaty : state.civic().treaties.active()) if (treaty.other(self).equals(other)) return true;
        return claimSighting(state, other) != null;
    }

    /** The other kingdom ids a text names as whole words, so king_1 is not read out of king_10. */
    public static List<String> namedIn(String self, String text, Iterable<String> ids) {
        List<String> named = new ArrayList<>();
        for (String id : ids)
            if (!id.equals(self) && java.util.regex.Pattern.compile("(?<![\\w-])" + java.util.regex.Pattern.quote(id) + "(?![\\w-])").matcher(text).find())
                named.add(id);
        return named;
    }

    /** "id claim seen at x,z" per known kingdom, or "location unknown" when none of its people saw the claim. */
    public static String others(String self, KingdomState state, Map<String, KingdomState> kingdoms) {
        List<String> known = new ArrayList<>();
        for (String other : kingdoms.keySet()) {
            if (!knows(self, state, other)) continue;
            Feature claim = claimSighting(state, other);
            known.add(other + (claim == null ? " (location unknown)" : " claim seen at " + claim.x + "," + claim.z
                + ("minecraft:overworld".equals(claim.dimension) ? "" : " in " + claim.dimension)));
        }
        return known.toString();
    }

    /** Standing offers of the known, standing kingdoms. */
    public static String offers(String self, KingdomState state, Map<String, KingdomState> kingdoms) {
        List<String> offers = new ArrayList<>();
        kingdoms.forEach((other, kingdom) -> {
            if (!kingdom.collapsed && knows(self, state, other)) offers.add(other + "=" + kingdom.offers);
        });
        return offers.toString();
    }

    private static Feature claimSighting(KingdomState state, String other) {
        if (state.geography == null) return null;
        for (Feature feature : GeographyMemory.of(state).features())
            if (feature.kind == FeatureKind.CLAIM && other.equals(feature.detail)) return feature;
        return null;
    }
}
