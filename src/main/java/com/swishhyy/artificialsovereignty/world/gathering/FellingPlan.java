package com.swishhyy.artificialsovereignty.world.gathering;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import java.util.ArrayDeque;
import java.util.Deque;

/** Transient progress of one fell_tree action: the logs still to fell, in order, and pacing. */
public final class FellingPlan {
    final BlockPos base;
    final Block log;
    final Deque<BlockPos> remaining;
    int attemptsOnCurrent;

    FellingPlan(BlockPos base, Block log, Deque<BlockPos> remaining) {
        this.base = base;
        this.log = log;
        this.remaining = new ArrayDeque<>(remaining);
    }
}
