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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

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
        boolean square = Government.contains(kingdom.centerX, kingdom.centerZ, x, z, Math.min(kingdom.government.radius, config.world().maxClaimRadius()));
        // Accords and secession can cede parts of the square away or annex areas (home dimension only).
        return kingdom.claimEstablished && com.swishhyy.artificialsovereignty.military.Territory.contains(kingdom.military, square, kingdom.kingDimension, x, z);
    }

    /** The block item for a validated blueprint item ID, or null when the ID names no placeable block. */
    public static BlockItem blockItem(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(GatheringSupport.id(id));
        return item instanceof BlockItem block ? block : null;
    }

    /** Like {@link #blockItem} but null for two-part blocks (doors, beds, tall plants), which projects never place. */
    public static BlockItem singleBlockItem(String id) {
        BlockItem item = blockItem(id);
        if (item == null) return null;
        BlockState state = item.getBlock().defaultBlockState();
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART) ? null : item;
    }
}
