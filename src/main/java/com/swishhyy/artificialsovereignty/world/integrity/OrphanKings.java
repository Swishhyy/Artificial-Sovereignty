package com.swishhyy.artificialsovereignty.world.integrity;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.Map;
import java.util.Set;

/**
 * Recognises a villager still tagged as a King that no kingdom's save names as its King, for example
 * after a backup restore left the old King standing while the restored state spawned a new one.
 */
public final class OrphanKings {
    public static final String KING_TAG = "artificial_sovereignty_king";
    public static final String KINGDOM_TAG_PREFIX = "as_";

    private OrphanKings() {}

    public static boolean isOrphan(Set<String> tags, String uuid, Map<String, KingdomState> kingdoms) {
        if (!tags.contains(KING_TAG)) return false;
        for (KingdomState kingdom : kingdoms.values()) if (uuid.equals(kingdom.kingUuid)) return false;
        return true;
    }

    /** True when some kingdom lists the villager as a citizen, so only its King tag may be removed. */
    public static boolean isCitizen(String uuid, Map<String, KingdomState> kingdoms) {
        for (KingdomState kingdom : kingdoms.values())
            for (var worker : kingdom.workers) if (uuid.equals(worker.uuid)) return true;
        return false;
    }

    /** The kingdom ID in the villager's {@code as_<id>} tag, or null when it has none. */
    public static String kingdomTag(Set<String> tags) {
        for (String tag : tags)
            if (tag.startsWith(KINGDOM_TAG_PREFIX)) return tag.substring(KINGDOM_TAG_PREFIX.length());
        return null;
    }
}
