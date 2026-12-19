package com.swishhyy.artificialsovereignty.world.mining;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.material.FluidState;

/**
 * Checks a miner makes before removing a block: liquid that would pour in, sand or gravel that
 * would fall on the miner, and holes the miner would walk into. Reads loaded blocks only.
 */
public final class MiningHazards {
    private MiningHazards() {}

    /** Position of lava or water in the block itself or touching one of its faces, or null. */
    public static BlockPos liquidAt(ServerLevel level, BlockPos target) {
        if (!level.getFluidState(target).isEmpty()) return target;
        for (Direction direction : Direction.values()) {
            BlockPos side = target.relative(direction);
            if (level.hasChunkAt(side) && !level.getFluidState(side).isEmpty()) return side.immutable();
        }
        return null;
    }

    public static String liquidName(ServerLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.LAVA) ? "lava" : fluid.is(FluidTags.WATER) ? "water" : "liquid";
    }

    /** True if sand, gravel or another falling block rests on the target and the miner is directly beneath its column. */
    public static boolean fallsOnMiner(ServerLevel level, BlockPos target, BlockPos minerFeet) {
        BlockPos above = target.above();
        return level.hasChunkAt(above) && level.getBlockState(above).getBlock() instanceof FallingBlock
            && minerFeet.getX() == target.getX() && minerFeet.getZ() == target.getZ() && minerFeet.getY() <= target.getY();
    }

    /** True if nothing solid would be under a cell the miner will walk on, so removing it opens a drop. */
    public static boolean openBelow(ServerLevel level, BlockPos floorCell) {
        BlockPos below = floorCell.below();
        return !level.hasChunkAt(below) || level.getBlockState(below).getCollisionShape(level, below).isEmpty();
    }

    /** One-line reason mine_block must not break this block, or null when it is safe. */
    public static String singleBlock(ServerLevel level, BlockPos target, BlockPos minerFeet) {
        BlockPos liquid = liquidAt(level, target);
        if (liquid != null) return liquidName(level, liquid) + " at " + liquid.toShortString() + " would flow in";
        if (fallsOnMiner(level, target, minerFeet)) return "a falling block above " + target.toShortString() + " would land on the miner";
        return null;
    }
}
