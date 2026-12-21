package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.Journey;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.navigation.WaypointPlanner;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import com.swishhyy.artificialsovereignty.entity.Citizen;

/**
 * Advances a journey by one attempt using short vanilla pathfinding hops inside active chunks. Hops
 * whose straight line crosses a drop deeper than a safe fall are skipped and the cliff remembered;
 * a stalled citizen opens a fence gate toward its goal where the kingdom may edit. A citizen riding a
 * tamed horse steers it, since a mob rider's navigation is its mount's.
 */
final class WaypointDriver {
    static final double ARRIVAL_DISTANCE = 2.5;
    private static final double WALK_SPEED = 0.9;

    enum Step { RUNNING, LEG_REACHED, FAILED }

    private WaypointDriver() {}

    static Step advance(ActionContext context, Journey journey) {
        Citizen actor = context.actor();
        ServerLevel level = context.level();
        Point here = Terrain.column(actor.blockPosition());
        Point goal = journey.goal();
        if (here.distanceTo(goal) <= ARRIVAL_DISTANCE) {
            actor.getNavigation().stop();
            return Step.LEG_REACHED;
        }
        if (journey.timedOut()) return fail(context, "timed out " + (int) here.distanceTo(goal) + " blocks from " + describe(goal));
        switch (journey.recordDistance(here.distanceTo(goal))) {
            // Real progress: keep the runtime's per-state attempt cap from ending a long journey; the journey's own timeout bounds it.
            case ADVANCED -> context.citizen().actionTicks = 1;
            case TURNED -> {
                if (journey.exhausted() && !com.swishhyy.artificialsovereignty.world.behavior.StuckWatch.dropThroughLeaves(actor, context.mayPass()))
                    return fail(context, "stuck at " + describe(here) + " after trying every heading toward " + describe(goal));
            }
            case STALLED -> CitizenMotion.openGateToward(level, actor, new BlockPos(goal.x(), actor.getBlockY(), goal.z()));
        }
        if (Pathmaker.climbing(context)) return Step.RUNNING;
        Point waypoint = journey.waypoint();
        if (waypoint != null) {
            if (here.distanceTo(waypoint) > ARRIVAL_DISTANCE && !actor.getNavigation().isDone()) return Step.RUNNING;
            journey.waypointReached();
        }
        for (Point candidate : WaypointPlanner.candidates(here, goal, journey.heading())) {
            BlockPos feet = Terrain.standing(level, candidate, actor.getBlockY());
            if (feet == null || Terrain.hazard(level, feet) != null) continue;
            BlockPos cliff = Terrain.cliffOnLine(level, actor.blockPosition(), feet);
            if (cliff != null) {
                GeographyMemory.of(context.kingdom()).observe(FeatureKind.DANGER, FeatureKind.CLIFF, cliff.getX(), cliff.getY(), cliff.getZ(),
                    Terrain.dimension(level), Terrain.day(level));
                continue;
            }
            if (actor.getNavigation().moveTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, WALK_SPEED)) {
                journey.setWaypoint(candidate);
                return Step.RUNNING;
            }
        }
        // Landing, a way down off a canopy, or working the way on (dig, bridge) before giving up on this heading.
        if (com.swishhyy.artificialsovereignty.world.behavior.StuckWatch.airborne(actor)
                || com.swishhyy.artificialsovereignty.world.behavior.StuckWatch.dropThroughLeaves(actor, context.mayPass())) return Step.RUNNING;
        // The goal is only x,z: aim at its surface where loaded, so a body high above it descends instead of bridging.
        int goalY = level.hasChunkAt(new BlockPos(goal.x(), 0, goal.z()))
            ? level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, goal.x(), goal.z()) : actor.getBlockY();
        if (Pathmaker.step(context, new BlockPos(goal.x(), goalY, goal.z())) != null) return Step.RUNNING;
        journey.turn();
        if (journey.exhausted())
            return fail(context, "no safe loaded path from " + describe(here) + " toward " + describe(goal) + " (each way is blocked, a drop of more than 3 blocks, or not loaded)");
        return Step.RUNNING;
    }

    private static Step fail(ActionContext context, String reason) {
        context.actor().getNavigation().stop();
        context.report().accept("Navigation stopped: " + reason);
        return Step.FAILED;
    }

    static String describe(Point point) {
        return point.x() + "," + point.z();
    }
}
