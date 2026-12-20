package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Alert;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Map;

/**
 * "answer_alert": walk to the newest live reinforcement alert of the kingdom (same dimension, within 64 blocks)
 * and succeed on arrival; fails when there is none in reach. Pair with attack, guard or hold_formation there.
 */
public final class AnswerAlertAction implements WorldAction {
    private static final double MAX_DISTANCE = 64;
    private static final double ARRIVAL_SQR = 16;
    private static final double RUN_SPEED = 1.0;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Citizen actor = context.actor();
        Alert alert = context.kingdom().military().latestAlert(context.server().overworld().getGameTime());
        if (alert == null || alert.by().equals(context.citizen().uuid)
            || !alert.dimension().equals(context.level().dimension().identifier().toString())) return Outcome.FAILURE;
        BlockPos point = new BlockPos(alert.x(), alert.y(), alert.z());
        if (!point.closerToCenterThan(actor.position(), MAX_DISTANCE)) {
            context.report().accept(Engagement.shortId(context.citizen().uuid) + " is too far from the alert at " + point.toShortString());
            return Outcome.FAILURE;
        }
        if (actor.blockPosition().distSqr(point) <= ARRIVAL_SQR) {
            actor.getNavigation().stop();
            return Outcome.SUCCESS;
        }
        if (!actor.getNavigation().isDone()) return Outcome.RUNNING;
        return actor.getNavigation().moveTo(point.getX() + .5, point.getY(), point.getZ() + .5, RUN_SPEED) ? Outcome.RUNNING : Outcome.FAILURE;
    }
}
