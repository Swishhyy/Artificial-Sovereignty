package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.navigation.Journey;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.navigation.WaypointPlanner;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

/** Advances a journey by one attempt using short vanilla pathfinding hops inside active chunks. */
final class WaypointDriver {
    static final double ARRIVAL_DISTANCE = 2.5;
    private static final double WALK_SPEED = 0.9;

    enum Step { RUNNING, LEG_REACHED, FAILED }

    private WaypointDriver() {}

    static Step advance(ActionContext context, Journey journey) {
        Villager actor = context.actor();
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
                if (journey.exhausted())
                    return fail(context, "stuck at " + describe(here) + " after trying every heading toward " + describe(goal));
            }
            case STALLED -> {}
        }
        Point waypoint = journey.waypoint();
        if (waypoint != null) {
            if (here.distanceTo(waypoint) > ARRIVAL_DISTANCE && !actor.getNavigation().isDone()) return Step.RUNNING;
            journey.waypointReached();
        }
        for (Point candidate : WaypointPlanner.candidates(here, goal, journey.heading())) {
            BlockPos feet = Terrain.surface(level, candidate, actor.getBlockY());
            if (feet == null || Terrain.hazard(level, feet) != null) continue;
            if (actor.getNavigation().moveTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, WALK_SPEED)) {
                journey.setWaypoint(candidate);
                return Step.RUNNING;
            }
        }
        journey.turn();
        if (journey.exhausted())
            return fail(context, "no safe loaded path from " + describe(here) + " toward " + describe(goal) + " (edge of the loaded area?)");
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
