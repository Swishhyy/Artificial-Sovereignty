package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.entity.Citizen;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;

/**
 * Notices a citizen that is trying to walk but has not moved, and works through ways out the way a player would:
 * hop and step aside, then clear soft blocks (leaves, plants) in the way where the kingdom may edit, then give up
 * on the current step so its job's failure path runs. Never teleports and never breaks protected blocks.
 */
public final class StuckWatch {
    /** How long a walking citizen may stay within {@link #MOVED_SQUARED} of one spot before it counts as stuck. */
    public static final int STUCK_TICKS = 200;
    private static final double MOVED_SQUARED = 1.5 * 1.5;
    private static final int SIDESTEP = 4;
    private static final double SIDESTEP_SPEED = 0.6;
    public static final int GIVE_UP_STRIKE = 3;

    private StuckWatch() {}

    /** Returns the strike reached this tick (1 to 3), or 0 when the citizen is moving, resting or only just stopped. */
    public static int check(CitizenState citizen, Citizen body, long tick) {
        double dx = body.getX() - citizen.stuckX, dy = body.getY() - citizen.stuckY, dz = body.getZ() - citizen.stuckZ;
        if (dx * dx + dz * dz > MOVED_SQUARED || Math.abs(dy) >= 1) {
            citizen.stuckX = body.getX();
            citizen.stuckY = body.getY();
            citizen.stuckZ = body.getZ();
            citizen.stuckSince = tick;
            citizen.stuckStrikes = 0;
            return 0;
        }
        if (!body.getNavigation().isInProgress() || body.isSleeping()) {
            citizen.stuckSince = tick;
            return 0;
        }
        if (tick - citizen.stuckSince < STUCK_TICKS) return 0;
        citizen.stuckSince = tick;
        return ++citizen.stuckStrikes;
    }

    /** Hop and walk to a random open spot nearby, which often frees a body wedged on a corner or in a hole. */
    public static void sidestep(Citizen body) {
        body.getNavigation().stop();
        body.getJumpControl().jump();
        var random = body.getRandom();
        body.getNavigation().moveTo(body.getX() + random.nextInt(2 * SIDESTEP + 1) - SIDESTEP, body.getY(),
            body.getZ() + random.nextInt(2 * SIDESTEP + 1) - SIDESTEP, SIDESTEP_SPEED);
    }

    /** Just spawned or mid-jump: Minecraft plans no path until the body lands, so a walk waits instead of failing. */
    public static boolean airborne(Citizen body) {
        return !body.onGround() && !body.isInLiquid() && !body.isPassenger();
    }

    /**
     * A body stranded on a forest canopy, where every way down is too far to drop, breaks the natural leaf under its
     * feet and comes down one layer, as a player would. Leaves someone placed are never broken.
     */
    public static boolean dropThroughLeaves(Citizen body, Predicate<BlockPos> mayEdit) {
        if (!(body.level() instanceof ServerLevel level) || !body.onGround()) return false;
        BlockPos below = body.blockPosition().below();
        var state = level.getBlockState(below);
        boolean natural = state.is(BlockTags.LEAVES) && !(state.hasProperty(LeavesBlock.PERSISTENT) && state.getValue(LeavesBlock.PERSISTENT));
        return natural && mayEdit.test(below) && level.destroyBlock(below, true, body);
    }

    /** Breaks leaves and replaceable plants around the body's feet and head; returns how many were cleared. */
    public static int clearSoftBlocks(ServerLevel level, Citizen body, Predicate<BlockPos> mayEdit) {
        int cleared = 0;
        BlockPos feet = body.blockPosition();
        for (Direction side : Direction.Plane.HORIZONTAL)
            for (BlockPos pos : new BlockPos[] {feet.relative(side), feet.relative(side).above(), feet.above(2)}) {
                var state = level.getBlockState(pos);
                boolean soft = state.is(BlockTags.LEAVES) || state.canBeReplaced() && !state.isAir() && state.getFluidState().isEmpty();
                if (soft && mayEdit.test(pos) && level.destroyBlock(pos, true, body)) cleared++;
            }
        body.getJumpControl().jump();
        return cleared;
    }
}
