package com.swishhyy.artificialsovereignty.world.players;

import net.minecraft.world.entity.Entity;
import com.swishhyy.artificialsovereignty.entity.Citizen;

/** Reads the kingdom tags the game puts on its villagers ("as_<kingId>"), which anyone near them can see. */
public final class Citizens {
    private static final String KINGDOM_TAG = "as_";
    private static final String KING_TAG = "artificial_sovereignty_king";

    private Citizens() {}

    /** The kingdom this villager belongs to, or null for anything else. */
    public static String kingdomOf(Entity entity) {
        if (!(entity instanceof Citizen)) return null;
        for (String tag : entity.entityTags()) if (tag.startsWith(KINGDOM_TAG)) return tag.substring(KINGDOM_TAG.length());
        return null;
    }

    public static boolean isKing(Entity entity) {
        return entity.entityTags().contains(KING_TAG);
    }
}
