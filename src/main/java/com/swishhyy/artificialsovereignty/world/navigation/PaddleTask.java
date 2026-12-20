package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.navigation.Point;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

/**
 * Paddles the boat a citizen sits in toward a column. Vanilla only reads paddle input from a player's
 * client, so the citizen applies the same forward push (0.04 per tick while facing the goal) and turns
 * the boat at a bounded rate; the server's own boat physics (water friction, collisions) do the rest.
 */
final class PaddleTask extends MotionTask {
    /** Forward push per tick of a player holding forward (AbstractBoat.controlBoat). */
    private static final float PADDLE_FORCE = 0.04f;
    private static final float TURN_DEGREES = 5;
    /** Only push while roughly facing the goal, as a player would turn first. */
    private static final float PUSH_CONE = 45;
    private static final double ARRIVAL = 2;
    /** No progress of at least a block in this many ticks means a shore or obstacle is in the way. */
    private static final int STALL_TICKS = 100;

    private final Point goal;
    private double best = Double.MAX_VALUE;
    private int sinceProgress;

    PaddleTask(Point goal) {
        this.goal = goal;
    }

    @Override
    void tick(ServerLevel level, Citizen actor) {
        if (!(actor.getVehicle() instanceof AbstractBoat boat)) {
            fail("no longer in a boat");
            return;
        }
        double dx = goal.x() + .5 - boat.getX(), dz = goal.z() + .5 - boat.getZ();
        double distance = Math.hypot(dx, dz);
        if (distance <= ARRIVAL) {
            done();
            return;
        }
        if (distance < best - 1) {
            best = distance;
            sinceProgress = 0;
        } else if (++sinceProgress > STALL_TICKS) {
            fail("stuck " + Math.round(distance) + " blocks short (shore or obstacle)");
            return;
        }
        float wanted = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
        float turn = Math.clamp(Mth.wrapDegrees(wanted - boat.getYRot()), -TURN_DEGREES, TURN_DEGREES);
        boat.setYRot(boat.getYRot() + turn);
        if (Math.abs(Mth.wrapDegrees(wanted - boat.getYRot())) < PUSH_CONE) {
            float yaw = boat.getYRot() * Mth.DEG_TO_RAD;
            boat.addDeltaMovement(Mth.sin(-yaw) * PADDLE_FORCE, 0, Mth.cos(yaw) * PADDLE_FORCE);
        }
    }
}
