package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

/** Level lookup, claim bounds and item resolution shared by construction and logistics. */
public final class Sites {
    private Sites() {}

    public static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    /** The level with this dimension identifier, or null if the server has none. */
    public static ServerLevel level(MinecraftServer server, String dimension) {
        for (ServerLevel level : server.getAllLevels()) if (dimension(level).equals(dimension)) return level;
        return null;
    }

    /** The claim test the game uses for edits, applied to a column; other permission checks happen at placement. */
    public static boolean inClaim(KingdomState kingdom, ModConfiguration config, int x, int z) {
        return kingdom.claimEstablished && Government.contains(kingdom.centerX, kingdom.centerZ, x, z,
            Math.min(kingdom.government.radius, config.world().maxClaimRadius()));
    }

    /** The block item for a validated blueprint item ID, or null when the ID names no placeable block. */
    public static BlockItem blockItem(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(GatheringSupport.id(id));
        return item instanceof BlockItem block ? block : null;
    }
}
