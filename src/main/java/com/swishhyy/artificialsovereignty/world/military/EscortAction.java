package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.UUID;

/**
 * "escort": stay {@code distance} behind the King or a fellow citizen for a watch, engaging permitted hostiles
 * that come within radius of the escorted one. Fails when the escorted one is not loaded within sight.
 */
public final class EscortAction implements WorldAction {
    private static final int DEFAULT_DISTANCE = 3;
    private static final int MIN_RADIUS = 4;
    private static final int MAX_RADIUS = 16;
    private static final int DEFAULT_RADIUS = 8;
    private static final int DEFAULT_WATCH = 30;
    private static final double IN_PLACE_SQR = 4;
    private static final double ESCORT_SPEED = 1.0;
    private static final String KING = "king";

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int distance = GuardAction.bounded(arguments, "distance", DEFAULT_DISTANCE, FollowLeaderAction.MIN_DISTANCE, FollowLeaderAction.MAX_DISTANCE);
        int radius = GuardAction.bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
        int watch = GuardAction.bounded(arguments, "watch", DEFAULT_WATCH, GuardAction.MIN_WATCH, GuardAction.MAX_WATCH);
        String target = arguments.getOrDefault("target", KING);
        String uuid = KING.equals(target) ? context.kingdom().kingUuid : target;
        if (uuid == null || !KING.equals(target) && context.kingdom().workers.stream().noneMatch(worker -> target.equals(worker.uuid)))
            throw new IllegalArgumentException("target must be king or the UUID of a citizen of your kingdom");
        Villager actor = context.actor();
        if (uuid.equals(context.citizen().uuid)) throw new IllegalArgumentException("a citizen cannot escort itself");
        Entity escorted = context.level().getEntity(UUID.fromString(uuid));
        if (escorted == null || !escorted.isAlive() || actor.distanceTo(escorted) > Engagement.SIGHT_RANGE) {
            context.report().accept(Engagement.shortId(context.citizen().uuid) + " lost sight of " + target + " it was escorting");
            return Outcome.FAILURE;
        }
        LivingEntity threat = Engagement.nearestTarget(context, escorted.position(), radius, null);
        if (threat != null) {
            Engagement.engage(context, threat);
            return Outcome.RUNNING;
        }
        Engagement.lowerShield(actor);
        Vec3 slot = escorted.position().subtract(Vec3.directionFromRotation(0, escorted.getYRot()).scale(distance));
        if (actor.position().distanceToSqr(slot) > IN_PLACE_SQR) actor.getNavigation().moveTo(slot.x, slot.y, slot.z, ESCORT_SPEED);
        return context.actionTicks() < watch ? Outcome.RUNNING : Outcome.SUCCESS;
    }
}
