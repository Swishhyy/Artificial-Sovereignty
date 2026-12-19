package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.construction.BlueprintExpansion;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FallingBlock;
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

    /** The claim test the game uses for edits (main claim or an outpost), applied to a column; other checks happen at placement. */
    public static boolean inClaim(KingdomState kingdom, ModConfiguration config, int x, int z) {
        return kingdom.claimEstablished && (Government.contains(kingdom.centerX, kingdom.centerZ, x, z,
            Math.min(kingdom.government.radius, config.world().maxClaimRadius()))
            || com.swishhyy.artificialsovereignty.construction.ConstructionRecords.inOutpost(kingdom.construction, x, z));
    }

    /** The project named by args "project" in the actor's dimension, or null after reporting why not. */
    static ConstructionProject project(ActionContext context, Map<String, String> args) {
        String id = args.get("project");
        var construction = context.kingdom().construction;
        ConstructionProject project = construction == null || id == null ? null : construction.projects.get(id);
        if (project == null) context.report().accept("No construction project named " + id + ".");
        else if (!project.dimension.equals(dimension(context.level()))) {
            context.report().accept("Project " + id + " is in " + project.dimension + ".");
            return null;
        }
        return project;
    }

    /**
     * The "build" primitive's design: the named blueprint expanded with the args' scale, params and
     * substitute; null after reporting why when it is unknown or cannot be expanded.
     */
    public static Blueprint buildDesign(Map<String, Blueprint> blueprints, Map<String, String> args, Consumer<String> report) {
        try {
            return BlueprintExpansion.expand(blueprints, args.get("blueprint"), BlueprintExpansion.Options.fromArgs(args));
        } catch (IllegalArgumentException invalid) {
            report.accept("Cannot build " + args.get("blueprint") + ": " + invalid.getMessage());
            return null;
        }
        boolean square = Government.contains(kingdom.centerX, kingdom.centerZ, x, z, Math.min(kingdom.government.radius, config.world().maxClaimRadius()));
        // Accords and secession can cede parts of the square away or annex areas (home dimension only).
        return kingdom.claimEstablished && com.swishhyy.artificialsovereignty.military.Territory.contains(kingdom.military, square, kingdom.kingDimension, x, z);
    }

    /** The block item for a validated blueprint item ID, or null when the ID names no placeable block. */
    public static BlockItem blockItem(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(GatheringSupport.id(id));
        return item instanceof BlockItem block ? block : null;
    }

    /** Block items projects can place: single blocks plus doors and beds, whose second half BlockPlacer places too. */
    public static BlockItem projectItem(String id) {
        BlockItem item = blockItem(id);
        if (item == null) return null;
        Block block = item.getBlock();
        return block instanceof DoorBlock || block instanceof BedBlock ? item : singleBlockItem(id);
    }

    /** Sand, gravel, concrete powder and other blocks that fall without support. */
    public static boolean falls(BlockItem item) {
        return item.getBlock() instanceof FallingBlock;
    }

    /** Like {@link #blockItem} but null for two-part blocks (doors, beds, tall plants), which projects never place. */
    public static BlockItem singleBlockItem(String id) {
        BlockItem item = blockItem(id);
        if (item == null) return null;
        BlockState state = item.getBlock().defaultBlockState();
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART) ? null : item;
    }
}
