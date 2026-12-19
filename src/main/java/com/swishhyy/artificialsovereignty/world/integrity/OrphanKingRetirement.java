package com.swishhyy.artificialsovereignty.world.integrity;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.world.entity.Entity;
import java.util.List;
import java.util.Map;

/**
 * Retires an orphaned King villager in place: removes its King tag and, unless it is a citizen, its
 * kingdom tag and King name. The villager and everything it carries stay in the world as a plain villager.
 */
public final class OrphanKingRetirement {
    private OrphanKingRetirement() {}

    /** The kingdom named by the villager's tag (null when untagged) and a journal summary. */
    public record Retired(String kingdom, String summary) {}

    /** Retires the entity when it is an orphaned King; null when it is not one. */
    public static Retired retireIfOrphan(Entity entity, Map<String, KingdomState> kingdoms) {
        String uuid = entity.getStringUUID();
        var tags = entity.entityTags();
        if (!OrphanKings.isOrphan(tags, uuid, kingdoms)) return null;
        String kingdom = OrphanKings.kingdomTag(tags);
        entity.removeTag(OrphanKings.KING_TAG);
        if (!OrphanKings.isCitizen(uuid, kingdoms)) {
            for (String tag : List.copyOf(tags)) if (tag.startsWith(OrphanKings.KINGDOM_TAG_PREFIX)) entity.removeTag(tag);
            entity.setCustomName(null);
            entity.setCustomNameVisible(false);
        }
        return new Retired(kingdom, "Retired villager " + uuid + " still tagged as a King of " + (kingdom == null ? "no kingdom" : kingdom)
            + " that the save does not name as King; it keeps its inventory as an ordinary villager.");
    }
}
