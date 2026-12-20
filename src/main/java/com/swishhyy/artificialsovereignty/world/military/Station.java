package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Formation;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.phys.Vec3;

/**
 * Holding one spot for a watch: engage permitted hostiles within radius of it, otherwise walk back and stand.
 * The watch only ends at the spot with nobody to fight, so a looped state never drifts. Shared by guard,
 * hold_formation and besiege.
 */
final class Station {
    /** How far from its spot a holder may stand before it walks back. */
    static final double TOLERANCE_SQR = 4;
    /** Farther than this the spot is not "here"; use travel to get there first. */
    static final double MAX_DISTANCE = 48;
    private static final double WALK_SPEED = 0.9;

    private Station() {}

    /** World position of a formation slot: {@code right} along the anchor's right hand, {@code back} behind its facing. */
    static Vec3 slot(Vec3 anchor, float yaw, Formation.Offset offset) {
        Vec3 facing = Vec3.directionFromRotation(0, yaw);
        Vec3 right = new Vec3(-facing.z, 0, facing.x);
        return anchor.add(right.scale(offset.right())).subtract(facing.scale(offset.back()));
    }

    static void requireNear(ActionContext context, BlockPos spot, String what) {
        if (!spot.closerToCenterThan(context.actor().position(), MAX_DISTANCE))
            throw new IllegalArgumentException(what + " is more than " + (int) MAX_DISTANCE + " blocks away; travel there first");
    }

    static Outcome hold(ActionContext context, BlockPos spot, Vec3 watched, int radius, int watch, String what) {
        Citizen actor = context.actor();
        LivingEntity target = Engagement.nearestTarget(context, watched, radius, null);
        if (target != null) {
            Engagement.engage(context, target);
            return Outcome.RUNNING;
        }
        Engagement.lowerShield(actor);
        if (actor.blockPosition().distSqr(spot) <= TOLERANCE_SQR) return context.actionTicks() < watch ? Outcome.RUNNING : Outcome.SUCCESS;
        if (actor.getNavigation().isDone() && !actor.getNavigation().moveTo(spot.getX() + .5, spot.getY(), spot.getZ() + .5, WALK_SPEED)) {
            context.report().accept(what + " cannot reach " + spot.toShortString());
            return Outcome.FAILURE;
        }
        return Outcome.RUNNING;
    }
}
