package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.Place;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.navigation.RouteFollower;
import java.util.ArrayList;
import java.util.List;

/** Resolves the King's named transport routes to stops in the actor's dimension and walks them. */
final class Routes {
    /** Within this distance of a stop the walker counts as standing at it. */
    static final double AT_STOP = 4;

    private Routes() {}

    /**
     * Follows the route from the stop nearest the actor, so an interrupted or restarted walk does not
     * double back. SUCCESS when standing at the last stop.
     */
    static Outcome follow(ActionContext context, String name, boolean reverse) {
        if (context.citizen().journey == null) {
            List<Point> stops = stops(context, name, reverse);
            int nearest = 0;
            for (int i = 1; i < stops.size(); i++)
                if (RouteFollower.distanceTo(context, stops.get(i)) <= RouteFollower.distanceTo(context, stops.get(nearest))) nearest = i;
            if (nearest == stops.size() - 1 && RouteFollower.distanceTo(context, stops.getLast()) <= AT_STOP) return Outcome.SUCCESS;
            return RouteFollower.follow(context, stops.subList(nearest, stops.size()));
        }
        return RouteFollower.follow(context, List.of());
    }

    static List<Point> stops(ActionContext context, String name, boolean reverse) {
        List<String> places = context.kingdom().economy().routes.get(name);
        if (places == null) {
            context.report().accept("No transport route named " + name + " (see the routes decision field).");
            throw new IllegalArgumentException("Unknown route " + name);
        }
        String dimension = context.level().dimension().identifier().toString();
        List<Point> stops = new ArrayList<>();
        for (String placeName : places) {
            Place place = GeographyMemory.of(context.kingdom()).places().get(placeName);
            if (place == null || !place.dimension().equals(dimension)) {
                context.report().accept("Route " + name + " stop " + placeName + " is not a named place in this dimension.");
                throw new IllegalArgumentException("Route " + name + " has unusable stop " + placeName);
            }
            stops.add(new Point(place.x(), place.z()));
        }
        if (reverse) java.util.Collections.reverse(stops);
        return stops;
    }
}
