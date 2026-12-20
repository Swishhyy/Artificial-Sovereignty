package com.swishhyy.artificialsovereignty.world.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Climbs a ladder (or vine) column by vanilla's own rule: a living entity on a climbable block that
 * presses into it or jumps rises at 0.2 blocks per tick, and slides down slowly without fall damage
 * when it does neither. Up ends on a landing beside or above the top; down ends on the ground.
 */
final class ClimbTask extends MotionTask {
    /** Ticks allowed per block of ladder before the climb counts as stuck. */
    private static final int TICKS_PER_BLOCK = 20;
    private static final int SPARE_TICKS = 60;
    private static final double SPEED = 0.5;

    private final BlockPos bottom;
    private final BlockPos top;
    private final boolean up;
    private BlockPos landing;
    private int ticks;

    ClimbTask(BlockPos bottom, BlockPos top, boolean up) {
        this.bottom = bottom.immutable();
        this.top = top.immutable();
        this.up = up;
    }

    @Override
    void tick(ServerLevel level, Villager actor) {
        if (++ticks > TICKS_PER_BLOCK * (top.getY() - bottom.getY() + 1) + SPARE_TICKS) {
            fail("stuck on the ladder at " + actor.blockPosition().toShortString());
            return;
        }
        if (up) climb(level, actor);
        else descend(actor);
    }

    private void climb(ServerLevel level, Villager actor) {
        if (actor.getBlockY() > top.getY()) {
            if (landing == null) landing = landing(level);
            if (landing == null) {
                fail("no room to step off the top of the ladder at " + top.toShortString());
                return;
            }
            if (actor.onGround() && actor.getBlockY() >= landing.getY()) {
                done();
                return;
            }
            actor.getMoveControl().setWantedPosition(landing.getX() + .5, landing.getY(), landing.getZ() + .5, SPEED);
            return;
        }
        actor.getMoveControl().setWantedPosition(top.getX() + .5, actor.getY() + 1, top.getZ() + .5, SPEED);
        actor.getJumpControl().jump();
    }

    private void descend(Villager actor) {
        if (actor.onGround() && actor.getBlockY() <= bottom.getY()) {
            done();
            return;
        }
        // Stepping into the column is the only push; once on the ladder the citizen slides down by itself.
        if (!actor.onClimbable()) actor.getMoveControl().setWantedPosition(top.getX() + .5, actor.getY(), top.getZ() + .5, SPEED);
    }

    /** A spot with room to stand just above the top rung: on the column itself or beside it. */
    private BlockPos landing(ServerLevel level) {
        BlockPos above = top.above();
        if (Terrain.standable(level, above)) return above;
        for (Direction side : Direction.Plane.HORIZONTAL)
            if (Terrain.standable(level, above.relative(side))) return above.relative(side);
        return null;
    }
}
