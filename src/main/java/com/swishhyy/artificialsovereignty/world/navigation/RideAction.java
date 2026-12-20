package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import java.util.Map;

/**
 * "ride": in a boat, paddle straight to x,z (up to 256 blocks); in a minecart, ride the rails (moved by
 * vanilla rail physics: slopes and powered rails) until the cart stops or passes within 3 blocks of the
 * optional x,z. Horses are steered by travel and move_to instead.
 */
public final class RideAction implements WorldAction {
    private static final int MAX_DISTANCE = 256;
    private static final double CART_ARRIVAL = 3;
    private static final double STILL_SPEED_SQR = 1.0E-4;
    /** Attempts (about a second each) a cart may stand still before the ride counts as over. */
    private static final int STILL_STEPS = 3;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Vehicles.requireAllowed();
        var actor = context.actor();
        Entity vehicle = actor.getVehicle();
        Point goal = arguments.containsKey("x") && arguments.containsKey("z")
            ? new Point(Integer.parseInt(arguments.get("x")), Integer.parseInt(arguments.get("z"))) : null;
        if (goal != null && Terrain.column(actor.blockPosition()).distanceTo(goal) > MAX_DISTANCE)
            throw new IllegalArgumentException("ride destination farther than " + MAX_DISTANCE + " blocks");
        if (vehicle instanceof AbstractBoat) return paddle(context, goal);
        if (vehicle instanceof Minecart cart) return rails(context, cart, goal);
        throw new IllegalArgumentException(vehicle == null ? "ride needs a mounted boat or minecart (use mount first)"
            : "on a horse use travel or move_to; they steer the horse");
    }

    private static Outcome paddle(ActionContext context, Point goal) {
        if (goal == null) throw new IllegalArgumentException("ride in a boat needs x,z");
        var actor = context.actor();
        PaddleTask task = context.actionTicks() == 1 ? null : CitizenMotion.task(actor, PaddleTask.class);
        if (task == null) {
            CitizenMotion.start(actor, new PaddleTask(goal));
            return Outcome.RUNNING;
        }
        return switch (task.status()) {
            case RUNNING -> {
                // The task's own stall check bounds the ride, not the runtime's per-state attempt cap.
                context.citizen().actionTicks = 1;
                yield Outcome.RUNNING;
            }
            case DONE -> {
                CitizenMotion.stop(actor);
                yield Outcome.SUCCESS;
            }
            case FAILED -> {
                CitizenMotion.stop(actor);
                context.report().accept("Boat ride stopped: " + task.failure());
                yield Outcome.FAILURE;
            }
        };
    }

    private static Outcome rails(ActionContext context, Minecart cart, Point goal) {
        NavigationRecord record = NavigationRecord.of(context.citizen());
        if (context.actionTicks() == 1) {
            record.cartStillSteps = 0;
            record.cartMoved = false;
        }
        if (goal != null && Terrain.column(cart.blockPosition()).distanceTo(goal) <= CART_ARRIVAL) return Outcome.SUCCESS;
        if (cart.getDeltaMovement().horizontalDistanceSqr() > STILL_SPEED_SQR) {
            record.cartMoved = true;
            record.cartStillSteps = 0;
            // A long ride is bounded by the track and the still check, not the per-state attempt cap.
            context.citizen().actionTicks = 1;
            return Outcome.RUNNING;
        }
        if (++record.cartStillSteps < STILL_STEPS) return Outcome.RUNNING;
        if (!record.cartMoved) {
            context.report().accept("The minecart at " + cart.blockPosition().toShortString() + " does not move (needs a slope or powered rails)");
            return Outcome.FAILURE;
        }
        if (goal == null) return Outcome.SUCCESS;
        context.report().accept("The minecart stopped at " + cart.blockPosition().toShortString() + ", short of " + goal.x() + "," + goal.z());
        return Outcome.FAILURE;
    }
}
