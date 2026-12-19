package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import java.util.Map;

/**
 * "dismount": get out of the current vehicle. With pickup=true the citizen then picks up the boat or
 * minecart it placed itself (the real item returns to its inventory), never anyone else's vehicle.
 */
public final class DismountAction implements WorldAction {
    private static final double PICKUP_REACH = 3;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        boolean pickup = Boolean.parseBoolean(arguments.getOrDefault("pickup", "false"));
        var actor = context.actor();
        Entity vehicle = actor.getVehicle();
        if (vehicle != null) actor.stopRiding();
        if (!pickup) return Outcome.SUCCESS;
        NavigationRecord record = NavigationRecord.of(context.citizen());
        Entity placed = Vehicles.loaded(context, record.placedVehicle);
        if (placed == null || !placed.isAlive()) {
            record.placedVehicle = null;
            context.report().accept("The vehicle this citizen placed is gone or not loaded here");
            return Outcome.FAILURE;
        }
        if (placed.isVehicle() || actor.distanceTo(placed) > PICKUP_REACH) {
            context.report().accept("Cannot pick up the vehicle at " + placed.blockPosition().toShortString() + " (occupied or out of reach)");
            return Outcome.FAILURE;
        }
        ItemStack item = new ItemStack(Vehicles.itemOf(placed));
        placed.discard();
        record.placedVehicle = null;
        GatheringSupport.giveOrDrop(context, List.of(item));
        return Outcome.SUCCESS;
    }
}
