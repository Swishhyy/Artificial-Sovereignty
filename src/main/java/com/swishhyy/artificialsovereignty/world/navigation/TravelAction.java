package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.Journey;
import com.swishhyy.artificialsovereignty.navigation.Place;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import java.util.List;
import java.util.Map;

/** "travel": walk to a distant surface column through successive waypoints in active chunks. */
public final class TravelAction implements WorldAction {
    public static final int MAX_DISTANCE = 512;
    /** Attempts (one per second) before giving up, independent of waypoint progress. */
    static final int TIMEOUT_ATTEMPTS = 900;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        var citizen = context.citizen();
        if (citizen.journey == null || context.actionTicks() == 1) {
            Point destination = destination(context, arguments);
            if (Terrain.column(context.actor().blockPosition()).distanceTo(destination) > MAX_DISTANCE)
                throw new IllegalArgumentException("Destination farther than " + MAX_DISTANCE + " blocks");
            citizen.journey = new Journey(Terrain.column(context.actor().blockPosition()), List.of(destination), TIMEOUT_ATTEMPTS);
        }
        Point goal = citizen.journey.goal();
        BlockPos arrival = Terrain.surface(context.level(), goal);
        String hazard = arrival == null ? null : Terrain.hazard(context.level(), arrival);
        if (hazard != null) {
            context.report().accept("Refused travel to " + WaypointDriver.describe(goal) + ": destination has " + hazard);
            return finish(context, Outcome.FAILURE);
        }
        return switch (WaypointDriver.advance(context, citizen.journey)) {
            case RUNNING -> Outcome.RUNNING;
            case LEG_REACHED -> finish(context, Outcome.SUCCESS);
            case FAILED -> finish(context, Outcome.FAILURE);
        };
    }

    private static Point destination(ActionContext context, Map<String, String> arguments) {
        if (arguments.containsKey("place")) {
            Place place = GeographyMemory.of(context.kingdom()).places().get(arguments.get("place"));
            if (place == null) throw new IllegalArgumentException("Unknown place");
            if (!place.dimension().equals(Terrain.dimension(context.level()))) throw new IllegalArgumentException("Place is in another dimension");
            return new Point(place.x(), place.z());
        }
        if (!arguments.containsKey("x") || !arguments.containsKey("z")) throw new IllegalArgumentException("Need x,z or place");
        return new Point(Integer.parseInt(arguments.get("x")), Integer.parseInt(arguments.get("z")));
    }

    private static Outcome finish(ActionContext context, Outcome outcome) {
        context.citizen().journey = null;
        return outcome;
    }
}
