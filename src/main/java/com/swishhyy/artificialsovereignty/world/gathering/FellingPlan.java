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
    /** Natural leaves to break for their drops after the logs, when clear_leaves=true; empty otherwise. */
    final Deque<BlockPos> leaves;
    int attemptsOnCurrent;
    /** actionTicks the next step of this same action will see; any other value means the plan is stale. */
    int expectedActionTicks = 1;
    /** The state entry (CitizenState.currentAction) that created this plan; another entry must plan afresh. */
    String actionKey;
    /** Extraction site credited with each felled log, or null. */
    final String site;

    FellingPlan(BlockPos base, Block log, Deque<BlockPos> remaining, Deque<BlockPos> leaves, String site) {
        this.site = site;
        this.base = base;
        this.log = log;
        this.remaining = new ArrayDeque<>(remaining);
        this.leaves = new ArrayDeque<>(leaves);
    }
}
