package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.item.Item;
import java.util.Map;

/**
 * "mount": get into the nearest usable boat, minecart or tamed saddled horse (vehicle=..., radius), or
 * place a carried boat/minecart item (item=..., at x,y,z or the remembered position: water surface or
 * rail) and get into it. Placing consumes the real item; the citizen remembers the vehicle it placed.
 */
public final class MountAction implements WorldAction {
    private static final int MIN_RADIUS = 1;
    private static final int MAX_RADIUS = 16;
    private static final int DEFAULT_RADIUS = 8;
    private static final double BOARDING_DISTANCE = 2;
    private static final double WALK_SPEED = 0.9;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Vehicles.requireAllowed();
        Citizen actor = context.actor();
        if (actor.getVehicle() != null) return Outcome.SUCCESS;
        Entity vehicle;
        if (arguments.containsKey("item")) {
            vehicle = Vehicles.loaded(context, NavigationRecord.of(context.citizen()).placedVehicle);
            if (vehicle == null || !Vehicles.usable(context, vehicle)) {
                Outcome placed = place(context, GatheringSupport.item(arguments.get("item")), GatheringSupport.position(context, arguments));
                if (placed != Outcome.SUCCESS) return placed;
                return Outcome.RUNNING;
            }
        } else {
            int radius = NavigationArguments.bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
            vehicle = Vehicles.nearest(context, Vehicles.kind(arguments.get("vehicle")), radius);
            if (vehicle == null) {
                context.report().accept("No free " + arguments.get("vehicle") + " you may use within " + radius + " blocks");
                return Outcome.FAILURE;
            }
        }
        if (actor.distanceTo(vehicle) > BOARDING_DISTANCE)
            return actor.getNavigation().moveTo(vehicle, WALK_SPEED) ? Outcome.RUNNING : fail(context, "No path to the vehicle at " + vehicle.blockPosition().toShortString());
        actor.getNavigation().stop();
        return actor.startRiding(vehicle) ? Outcome.SUCCESS : fail(context, "Could not get into the vehicle at " + vehicle.blockPosition().toShortString());
    }

    /** Walks within reach of the spot, then places one carried vehicle item there. */
    private static Outcome place(ActionContext context, Item item, BlockPos pos) {
        if (!GatheringSupport.loaded(context.level(), pos) || !context.mayEdit().test(pos))
            return fail(context, "Cannot place a vehicle at " + pos.toShortString() + " (unloaded, outside the claim or protected)");
        if (PhysicalInventory.count(context.actor().getInventory(), item) < 1) return fail(context, "Not carrying " + item);
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        Entity vehicle = Vehicles.create(context, item, pos);
        if (!context.level().noCollision(vehicle, vehicle.getBoundingBox()) || !context.level().addFreshEntity(vehicle))
            return fail(context, "No room for the vehicle at " + pos.toShortString());
        PhysicalInventory.take(context.actor().getInventory(), item, 1);
        NavigationRecord.of(context.citizen()).placedVehicle = vehicle.getUUID().toString();
        return Outcome.SUCCESS;
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
