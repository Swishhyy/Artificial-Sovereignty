package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Formation;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.Platoon;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.Entity;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "follow_leader": take this citizen's slot behind its squad leader, in the squad's formation (without one,
 * {@code distance} straight behind). A squad leader whose squad is in a platoon takes its squad's place in a
 * line behind the platoon officer. Succeeds once in place; fails when the one to follow is not loaded nearby.
 */
public final class FollowLeaderAction implements WorldAction {
    static final int MIN_DISTANCE = 2;
    static final int MAX_DISTANCE = 8;
    private static final int DEFAULT_DISTANCE = 3;
    private static final double IN_PLACE_SQR = 2.25;
    private static final double MARCH_SPEED = 1.0;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int distance = GuardAction.bounded(arguments, "distance", DEFAULT_DISTANCE, MIN_DISTANCE, MAX_DISTANCE);
        Citizen actor = context.actor();
        String self = actor.getUUID().toString();
        Military military = context.kingdom().military();
        String squadName = military.squadOf(self);
        if (squadName == null) throw new IllegalArgumentException("not a member of any squad");
        Squad squad = military.squads.get(squadName);
        String followed;
        Formation.Offset offset;
        if (self.equals(squad.leader())) {
            String platoonName = military.platoonOf(squadName);
            Platoon platoon = platoonName == null ? null : military.platoons.get(platoonName);
            if (platoon == null || platoon.officer().equals(self)) throw new IllegalArgumentException("the squad leader has nobody to follow");
            followed = platoon.officer();
            offset = new Formation(Formation.Shape.LINE.id(), distance).slot(platoon.squads().indexOf(squadName), platoon.squads().size());
        } else {
            if (squad.leader() == null) throw new IllegalArgumentException("your squad has no leader");
            followed = squad.leader();
            List<String> followers = squad.members().stream().filter(member -> !member.equals(squad.leader())).toList();
            offset = squad.formation() == null ? new Formation.Offset(0, distance)
                : squad.formation().slot(followers.indexOf(self), followers.size());
        }
        Entity leader = context.level().getEntity(UUID.fromString(followed));
        if (leader == null || !leader.isAlive() || actor.distanceTo(leader) > Engagement.SIGHT_RANGE) {
            context.report().accept(Engagement.shortId(self) + " cannot see " + Engagement.shortId(followed) + " to follow");
            return Outcome.FAILURE;
        }
        Vec3 slot = Station.slot(leader.position(), leader.getYRot(), offset);
        if (actor.position().distanceToSqr(slot) <= IN_PLACE_SQR) {
            actor.getNavigation().stop();
            actor.getLookControl().setLookAt(leader);
            return Outcome.SUCCESS;
        }
        return actor.getNavigation().moveTo(slot.x, slot.y, slot.z, MARCH_SPEED) ? Outcome.RUNNING : Outcome.FAILURE;
    }
}
