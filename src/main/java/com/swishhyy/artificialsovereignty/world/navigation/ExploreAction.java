package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.navigation.Journey;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.navigation.WaypointPlanner;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import java.util.List;
import java.util.Map;

/** "explore": walk a direction or a spiral and remember notable features seen on the way. */
public final class ExploreAction implements WorldAction {
    public static final int MIN_DISTANCE = 16;
    public static final int MAX_DISTANCE = 256;
    private static final int DEFAULT_DISTANCE = 64;
    private static final int TIMEOUT_ATTEMPTS = 600;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        var citizen = context.citizen();
        if (citizen.journey == null || context.actionTicks() == 1) citizen.journey = new Journey(Terrain.column(context.actor().blockPosition()), route(context, arguments), TIMEOUT_ATTEMPTS);
        Journey journey = citizen.journey;
        journey.addDiscoveries(FeatureScanner.scan(context));
        return switch (WaypointDriver.advance(context, journey)) {
            case RUNNING -> Outcome.RUNNING;
            case LEG_REACHED -> {
                if (!journey.finishLeg()) yield Outcome.RUNNING;
                context.report().accept("Exploration finished at " + context.actor().blockPosition().toShortString()
                    + " with " + journey.discoveries() + " new features recorded");
                citizen.journey = null;
                yield Outcome.SUCCESS;
            }
            case FAILED -> {
                // One unreachable point (water, the loaded edge) should not end the whole walk: go on to the next.
                if (!journey.timedOut() && !journey.onLastLeg()) {
                    journey.finishLeg();
                    yield Outcome.RUNNING;
                }
                citizen.journey = null;
                if (journey.discoveries() == 0) yield Outcome.FAILURE;
                context.report().accept("Exploration ended early at " + context.actor().blockPosition().toShortString()
                    + " (could not reach its last point) with " + journey.discoveries() + " new features recorded");
                yield Outcome.SUCCESS;
            }
        };
    }

    private static List<Point> route(ActionContext context, Map<String, String> arguments) {
        int distance = arguments.containsKey("distance") ? Integer.parseInt(arguments.get("distance")) : DEFAULT_DISTANCE;
        if (distance < MIN_DISTANCE || distance > MAX_DISTANCE)
            throw new IllegalArgumentException("distance must be " + MIN_DISTANCE + "-" + MAX_DISTANCE);
        Point start = Terrain.column(context.actor().blockPosition());
        String direction = arguments.getOrDefault("direction", "spiral");
        return direction.equals("spiral") ? WaypointPlanner.spiralRoute(start, distance, WaypointPlanner.SPIRAL_SPACING)
            : WaypointPlanner.directionRoute(start, direction, distance);
    }
}
