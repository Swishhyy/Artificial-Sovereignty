package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.UUID;

/**
 * "follow_leader": take position a formation distance behind the squad leader. Succeeds once in place;
 * fails when the leader is not loaded nearby, since nobody is tracked beyond sight.
 */
public final class FollowLeaderAction implements WorldAction {
    static final int MIN_DISTANCE = 2;
    static final int MAX_DISTANCE = 8;
    private static final int DEFAULT_DISTANCE = 3;
    private static final double IN_PLACE_SQR = 2.25;
    private static final double MARCH_SPEED = 1.0;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int distance = GuardAction.bounded(arguments, "distance", DEFAULT_DISTANCE, MIN_DISTANCE, MAX_DISTANCE);
        Villager actor = context.actor();
        Squad squad = RallyAction.squad(context);
        if (squad.leader() == null) throw new IllegalArgumentException("your squad has no leader");
        if (squad.leader().equals(actor.getUUID().toString())) throw new IllegalArgumentException("the squad leader has nobody to follow");
        Entity leader = context.level().getEntity(UUID.fromString(squad.leader()));
        if (leader == null || !leader.isAlive() || actor.distanceTo(leader) > Engagement.SIGHT_RANGE) {
            context.report().accept(Engagement.shortId(actor.getUUID().toString()) + " cannot see its squad leader");
            return Outcome.FAILURE;
        }
        Vec3 facing = Vec3.directionFromRotation(0, leader.getYRot());
        Vec3 slot = leader.position().subtract(facing.scale(distance));
        if (actor.position().distanceToSqr(slot) <= IN_PLACE_SQR) {
            actor.getNavigation().stop();
            actor.getLookControl().setLookAt(leader);
            return Outcome.SUCCESS;
        }
        return actor.getNavigation().moveTo(slot.x, slot.y, slot.z, MARCH_SPEED) ? Outcome.RUNNING : Outcome.FAILURE;
    }
}
