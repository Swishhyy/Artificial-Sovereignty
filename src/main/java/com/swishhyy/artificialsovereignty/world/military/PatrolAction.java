package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.PatrolRoute;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.Place;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * "patrol": walk one lap of a closed route of surface waypoints, engaging permitted hostiles seen within
 * radius on the way. Succeeds when the lap is complete; loop the state to keep patrolling.
 */
public final class PatrolAction implements WorldAction {
    static final int MIN_RADIUS = 4;
    static final int MAX_RADIUS = 16;
    private static final int DEFAULT_RADIUS = 8;
    private static final double ARRIVAL_DISTANCE = 2.5;
    private static final double WALK_SPEED = 0.9;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = GuardAction.bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
        List<Point> route = route(context, arguments);
        Citizen actor = context.actor();
        CombatState state = CombatState.of(context.citizen());
        if (context.actionTicks() == 1) {
            state.patrolLeg = 0;
            Point start = column(actor.blockPosition());
            if (start.distanceTo(route.getFirst()) > PatrolRoute.MAX_LEG)
                throw new IllegalArgumentException("patrol route starts more than " + PatrolRoute.MAX_LEG + " blocks away; travel there first");
        }
        LivingEntity target = Engagement.nearestTarget(context, actor.position(), radius, null);
        if (target != null) {
            Engagement.engage(context, target);
            return Outcome.RUNNING;
        }
        Engagement.lowerShield(actor);
        Point waypoint = route.get(state.patrolLeg);
        if (column(actor.blockPosition()).distanceTo(waypoint) <= ARRIVAL_DISTANCE) {
            actor.getNavigation().stop();
            state.patrolLeg++;
            if (state.patrolLeg == route.size()) return Outcome.SUCCESS;
            // Reaching a waypoint is progress: restart the per-state attempt budget for the next leg, as travel does.
            context.citizen().actionTicks = 1;
            return Outcome.RUNNING;
        }
        if (!actor.getNavigation().isDone()) return Outcome.RUNNING;
        BlockPos feet = surface(context.level(), waypoint);
        String refusal = feet == null ? "is not loaded" : hazard(context.level(), feet);
        if (refusal == null && actor.getNavigation().moveTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, WALK_SPEED)) return Outcome.RUNNING;
        context.report().accept("Patrol stopped: waypoint " + waypoint.x() + "," + waypoint.z() + " " + (refusal == null ? "has no path" : refusal));
        return Outcome.FAILURE;
    }

    private static List<Point> route(ActionContext context, Map<String, String> arguments) {
        if (arguments.containsKey("route")) return PatrolRoute.parse(arguments.get("route"));
        if (!arguments.containsKey("places")) throw new IllegalArgumentException("patrol needs route=x,z;x,z;... or places=a,b,...");
        String dimension = context.level().dimension().identifier().toString();
        List<Point> points = new ArrayList<>();
        for (String name : PatrolRoute.placeNames(arguments.get("places"))) {
            Place place = GeographyMemory.of(context.kingdom()).places().get(name);
            if (place == null) throw new IllegalArgumentException("Unknown place " + name);
            if (!place.dimension().equals(dimension)) throw new IllegalArgumentException("Place " + name + " is in another dimension");
            points.add(new Point(place.x(), place.z()));
        }
        return PatrolRoute.validate(points);
    }

    private static Point column(BlockPos pos) {
        return new Point(pos.getX(), pos.getZ());
    }

    /** Standing spot on an entity-ticking column, or null when it is not active. */
    private static BlockPos surface(ServerLevel level, Point column) {
        BlockPos base = new BlockPos(column.x(), 0, column.z());
        if (!level.isPositionEntityTicking(base)) return null;
        return new BlockPos(column.x(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.x(), column.z()), column.z());
    }

    private static String hazard(ServerLevel level, BlockPos feet) {
        for (BlockPos probe : new BlockPos[] {feet, feet.above(), feet.below()}) {
            String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(probe).getBlock()).toString();
            if (FeatureKind.isDangerous(id)) return "has " + id;
        }
        return null;
    }
}
