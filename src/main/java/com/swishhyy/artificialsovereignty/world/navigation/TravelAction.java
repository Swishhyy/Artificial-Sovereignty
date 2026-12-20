package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.PatrolRoute;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.Journey;
import com.swishhyy.artificialsovereignty.navigation.Place;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.navigation.TravelRoute;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * "travel": walk (or ride a mounted horse) to a distant column, or through a multi-stop route, in
 * successive waypoints inside active chunks. Long stretches are split into chained legs. With
 * arrive=exact the last stop's y is honoured with a final local path; otherwise travel ends at the
 * standing spot of the column. A completed route is remembered in the kingdom's geography.
 */
public final class TravelAction implements WorldAction {
    /** Attempts (one per second) allowed per leg before giving up, independent of waypoint progress. */
    static final int TIMEOUT_ATTEMPTS_PER_LEG = 900;
    private static final double EXACT_ARRIVAL = 1.5;
    private static final double WALK_SPEED = 0.9;

    /** Stops in order and, for arrive=exact, the height to finish at. */
    private record Target(List<Point> stops, Integer exactY) {}

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        var citizen = context.citizen();
        Target target = target(context, arguments);
        if (citizen.journey == null || context.actionTicks() == 1) {
            Point start = Terrain.column(context.actor().blockPosition());
            List<Point> legs = TravelRoute.chain(start, target.stops());
            citizen.journey = new Journey(start, legs, TIMEOUT_ATTEMPTS_PER_LEG * legs.size());
        }
        Journey journey = citizen.journey;
        if (journey.complete()) return arriveExactly(context, journey, target.exactY());
        if (journey.onLastLeg() && target.exactY() == null) {
            BlockPos arrival = Terrain.standing(context.level(), journey.goal(), context.actor().getBlockY());
            String hazard = arrival == null ? null : Terrain.hazard(context.level(), arrival);
            if (hazard != null) {
                context.report().accept("Refused travel to " + WaypointDriver.describe(journey.goal()) + ": destination has " + hazard);
                return finish(context, Outcome.FAILURE);
            }
        }
        return switch (WaypointDriver.advance(context, journey)) {
            case RUNNING -> Outcome.RUNNING;
            case LEG_REACHED -> !journey.finishLeg() || target.exactY() != null ? Outcome.RUNNING : arrived(context, journey);
            case FAILED -> finish(context, Outcome.FAILURE);
        };
    }

    /** Final local path to the exact block once every leg is done. */
    private static Outcome arriveExactly(ActionContext context, Journey journey, int y) {
        var actor = context.actor();
        Point column = journey.destination();
        BlockPos exact = new BlockPos(column.x(), y, column.z());
        if (actor.position().distanceTo(Vec3.atBottomCenterOf(exact)) <= EXACT_ARRIVAL) {
            actor.getNavigation().stop();
            return arrived(context, journey);
        }
        String hazard = Terrain.hazard(context.level(), exact);
        if (hazard != null) {
            context.report().accept("Refused travel to " + exact.toShortString() + ": destination has " + hazard);
            return finish(context, Outcome.FAILURE);
        }
        Journey.Progress progress = journey.recordDistance(actor.position().distanceTo(Vec3.atBottomCenterOf(exact)));
        if (journey.timedOut() || progress == Journey.Progress.TURNED && journey.exhausted()) {
            context.report().accept("Navigation stopped: no path into " + exact.toShortString() + " from the column above it");
            return finish(context, Outcome.FAILURE);
        }
        if (actor.getNavigation().isDone()) actor.getNavigation().moveTo(exact.getX() + .5, exact.getY(), exact.getZ() + .5, WALK_SPEED);
        return Outcome.RUNNING;
    }

    private static Outcome arrived(ActionContext context, Journey journey) {
        BlockPos here = context.actor().blockPosition();
        GeographyMemory.of(context.kingdom()).recordRoute(journey.origin(), here.getX(), here.getY(), here.getZ(),
            Terrain.dimension(context.level()), Terrain.day(context.level()));
        return finish(context, Outcome.SUCCESS);
    }

    private static Target target(ActionContext context, Map<String, String> arguments) {
        boolean exact = switch (arguments.getOrDefault("arrive", "surface")) {
            case "surface" -> false;
            case "exact" -> true;
            default -> throw new IllegalArgumentException("arrive must be surface or exact");
        };
        if (arguments.containsKey("route") || arguments.containsKey("places")) {
            if (exact) throw new IllegalArgumentException("arrive=exact needs a single destination (x,y,z or place)");
            return new Target(arguments.containsKey("route") ? TravelRoute.parse(arguments.get("route")) : placeStops(context, arguments.get("places")), null);
        }
        if (arguments.containsKey("nearest")) {
            if (exact) throw new IllegalArgumentException("arrive=exact needs x,y,z or place, not nearest");
            var feature = GeographyMemory.of(context.kingdom()).nearest(arguments.get("nearest"), Terrain.dimension(context.level()),
                context.actor().getBlockX(), context.actor().getBlockZ(), context.server().overworld().getGameTime() / 24000L);
            if (feature == null) {
                context.report().accept("travel nearest=" + arguments.get("nearest") + ": the kingdom remembers no such place in this"
                    + " dimension; explore or scout first.");
                throw new IllegalArgumentException("No remembered " + arguments.get("nearest"));
            }
            return new Target(List.of(new Point(feature.x, feature.z)), null);
        }
        if (arguments.containsKey("place")) {
            Place place = place(context, arguments.get("place"));
            return new Target(List.of(new Point(place.x(), place.z())), exact ? place.y() : null);
        }
        if (!arguments.containsKey("x") || !arguments.containsKey("z")) throw new IllegalArgumentException("travel needs x,z, place, nearest, route or places");
        if (exact && !arguments.containsKey("y")) throw new IllegalArgumentException("arrive=exact needs y");
        Point column = new Point(Integer.parseInt(arguments.get("x")), Integer.parseInt(arguments.get("z")));
        return new Target(List.of(column), exact ? Integer.parseInt(arguments.get("y")) : null);
    }

    private static List<Point> placeStops(ActionContext context, String names) {
        List<Point> stops = new ArrayList<>();
        for (String name : PatrolRoute.placeNames(names)) {
            Place place = place(context, name);
            stops.add(new Point(place.x(), place.z()));
        }
        return stops;
    }

    private static Place place(ActionContext context, String name) {
        Place place = GeographyMemory.of(context.kingdom()).places().get(name);
        if (place == null) throw new IllegalArgumentException("Unknown place " + name);
        if (!place.dimension().equals(Terrain.dimension(context.level()))) throw new IllegalArgumentException("Place " + name + " is in another dimension");
        return place;
    }

    private static Outcome finish(ActionContext context, Outcome outcome) {
        context.citizen().journey = null;
        return outcome;
    }
}
