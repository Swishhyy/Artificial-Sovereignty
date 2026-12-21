package com.swishhyy.artificialsovereignty.world.housing;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Keeps beds and bright lights off ground that will not last: ice melts beside light (block light 12 or more), leaves go with their tree,
 * and sand, gravel and concrete powder fall when what is under them goes.
 */
public final class Footing {
    /** Block light at or above which a block counts as a light that melts nearby ice. */
    static final int MELTING_LIGHT = 12;
    /** Torch light falls by one per block, so ice within this many blocks of a bright light melts. */
    private static final int MELT_REACH = 2;

    private Footing() {}

    /** Why {@code placed} at pos (and its second half, if any) would not last, or null when the ground is fine. */
    public static String problem(ServerLevel level, BlockPos pos, BlockState placed, BlockPos second) {
        boolean bed = placed.getBlock() instanceof BedBlock;
        boolean light = placed.getLightEmission() >= MELTING_LIGHT;
        if (!bed && !light) return null;
        for (BlockPos cell : second == null ? java.util.List.of(pos) : java.util.List.of(pos, second)) {
            String under = weak(level.getBlockState(cell.below()));
            if (under != null) return under + " under it";
        }
        if (light && iceNear(level, pos)) return "ice within " + MELT_REACH + " blocks would melt from its light";
        return null;
    }

    private static String weak(BlockState below) {
        if (below.is(Blocks.ICE) || below.is(Blocks.FROSTED_ICE)) return "ice (it melts near light)";
        if (below.is(net.minecraft.tags.BlockTags.LEAVES)) return "leaves (they go when the tree is felled or decays)";
        if (below.getBlock() instanceof FallingBlock) return BuiltInRegistries.BLOCK.getKey(below.getBlock()).getPath() + " (it can fall away)";
        return null;
    }

    private static boolean iceNear(ServerLevel level, BlockPos pos) {
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-MELT_REACH, -MELT_REACH, -MELT_REACH), pos.offset(MELT_REACH, MELT_REACH, MELT_REACH)))
            if (near.distManhattan(pos) <= MELT_REACH && level.hasChunkAt(near)
                && (level.getBlockState(near).is(Blocks.ICE) || level.getBlockState(near).is(Blocks.FROSTED_ICE))) return true;
        return false;
    }
}
