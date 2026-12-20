package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.governance.Polity;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.server.level.ServerPlayer;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Map;

/**
 * "escort_prisoner": lead an arrested player to the prison on foot. The citizen walks only while the player keeps
 * up, waits when they fall behind, and succeeds when both stand in the prison; the player chose to follow,
 * so they are then in custody awaiting trial. Nobody is moved or held by force.
 */
public final class EscortAction implements WorldAction {
    /** The escort waits for a player farther than this. */
    private static final double FOLLOW_DISTANCE_SQR = 36;
    private static final int SEARCH_RADIUS = 16;
    private static final double ESCORT_SPEED = 0.6;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        CivicAuthority civic = CivicAuthority.active();
        if (!civic.custody().arrestsAllowed()) throw new IllegalArgumentException(Custody.ARRESTS_DISABLED);
        ArrestAction.requirePower(context, "arrest");
        Polity.Prison prison = context.kingdom().government.polity().prison;
        if (prison == null) throw new IllegalArgumentException("no prison; define one with civics.prison");
        String dimension = context.level().dimension().identifier().toString();
        if (!prison.dimension().equals(dimension)) throw new IllegalArgumentException("the prison is in another dimension");
        ServerPlayer prisoner = ArrestAction.nearestSuspect(context, arguments.get("name"), SEARCH_RADIUS, true);
        if (prisoner == null) {
            context.report().accept("escort_prisoner: no arrested player within " + SEARCH_RADIUS + " blocks.");
            return Outcome.FAILURE;
        }
        Citizen actor = context.actor();
        boolean escortInside = prison.contains(dimension, actor.getBlockX(), actor.getBlockY(), actor.getBlockZ());
        boolean prisonerInside = prison.contains(dimension, prisoner.getBlockX(), prisoner.getBlockY(), prisoner.getBlockZ());
        if (escortInside && prisonerInside) {
            actor.getNavigation().stop();
            civic.custody().imprison(context.server(), context.kingId(), context.kingdom(), prisoner, "escorted by " + actor.getName().getString());
            return Outcome.SUCCESS;
        }
        if (actor.distanceToSqr(prisoner) > FOLLOW_DISTANCE_SQR || escortInside) {
            actor.getNavigation().stop();
            actor.getLookControl().setLookAt(prisoner, 30f, 30f);
            return Outcome.RUNNING;
        }
        if (!actor.getNavigation().isDone()) return Outcome.RUNNING;
        return actor.getNavigation().moveTo(prison.x() + .5, prison.y(), prison.z() + .5, ESCORT_SPEED) ? Outcome.RUNNING : Outcome.FAILURE;
    }
}
