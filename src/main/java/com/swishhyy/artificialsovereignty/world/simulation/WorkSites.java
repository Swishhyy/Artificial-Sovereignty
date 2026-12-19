package com.swishhyy.artificialsovereignty.world.simulation;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Whether the work site an estimate relies on still exists near the returning citizen: farmland or crops
 * for harvests, logs for felling, the station block for furnaces, stonecutters and smithing, and live
 * animals for shearing and milking. Crafting and mining need no site. Bounded loaded-world checks only.
 */
final class WorkSites {
    static final int RADIUS = 8;
    static final int HEIGHT = 4;

    private static final Map<String, Predicate<BlockState>> BLOCK_SITES = Map.of(
        "harvest", WorkSites::farm,
        "harvest_plant", WorkSites::farm,
        "fell_tree", state -> state.is(BlockTags.LOGS),
        "furnace", state -> state.getBlock() instanceof AbstractFurnaceBlock,
        "stonecut", state -> state.is(Blocks.STONECUTTER),
        "smith", state -> state.is(Blocks.SMITHING_TABLE));

    private WorkSites() {}

    private static boolean farm(BlockState state) {
        return state.is(Blocks.FARMLAND) || state.is(BlockTags.CROPS);
    }

    /** The first missing site among the producing sources, or null when all are present. */
    static String missing(ServerLevel level, Villager actor, List<String> sources) {
        for (String source : sources) {
            boolean present = switch (source) {
                case "shear" -> !level.getEntitiesOfClass(Sheep.class, actor.getBoundingBox().inflate(RADIUS), Sheep::isAlive).isEmpty();
                case "milk" -> !level.getEntitiesOfClass(AbstractCow.class, actor.getBoundingBox().inflate(RADIUS), AbstractCow::isAlive).isEmpty();
                default -> {
                    Predicate<BlockState> site = BLOCK_SITES.get(source);
                    yield site == null || blockNearby(level, actor.blockPosition(), site);
                }
            };
            if (!present) return "no " + source + " work site within " + RADIUS + " blocks";
        }
        return null;
    }

    private static boolean blockNearby(ServerLevel level, BlockPos center, Predicate<BlockState> site) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -HEIGHT, -RADIUS), center.offset(RADIUS, HEIGHT, RADIUS)))
            if (level.hasChunkAt(pos) && site.test(level.getBlockState(pos))) return true;
        return false;
    }
}
