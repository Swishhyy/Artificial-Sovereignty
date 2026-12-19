package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.navigation.Journey;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import java.util.List;

/** Walks a multi-stop route with the same short, loaded-chunk hops as travel; used by transport routes. */
public final class RouteFollower {
    private RouteFollower() {}

    /** One attempt along {@code stops}, keeping progress in the citizen's journey; SUCCESS after the last stop. */
    public static Outcome follow(ActionContext context, List<Point> stops) {
        var citizen = context.citizen();
        if (citizen.journey == null) {
            Point here = Terrain.column(context.actor().blockPosition());
            if (here.distanceTo(stops.getFirst()) > TravelAction.MAX_DISTANCE)
                throw new IllegalArgumentException("Route starts farther than " + TravelAction.MAX_DISTANCE + " blocks away");
            citizen.journey = new Journey(stops, TravelAction.TIMEOUT_ATTEMPTS * stops.size());
        }
        return switch (WaypointDriver.advance(context, citizen.journey)) {
            case RUNNING -> Outcome.RUNNING;
            case LEG_REACHED -> {
                if (citizen.journey.finishLeg()) {
                    citizen.journey = null;
                    yield Outcome.SUCCESS;
                }
                // Reaching a stop is progress, as in patrol: restart the per-state attempt budget.
                citizen.actionTicks = 1;
                yield Outcome.RUNNING;
            }
            case FAILED -> {
                citizen.journey = null;
                yield Outcome.FAILURE;
            }
        };
    }

    public static double distanceTo(ActionContext context, Point point) {
        return Terrain.column(context.actor().blockPosition()).distanceTo(point);
    }
}
