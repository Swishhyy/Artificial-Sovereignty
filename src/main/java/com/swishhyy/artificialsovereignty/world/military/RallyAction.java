package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Map;

/** "rally": walk to the rally point of the citizen's own squad. */
public final class RallyAction implements WorldAction {
    /** Rally is a local muster; farther points need travel first. */
    static final double MAX_DISTANCE = 48;
    private static final double ARRIVAL_DISTANCE_SQR = 6.25;
    private static final double MARCH_SPEED = 0.9;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Citizen actor = context.actor();
        Squad squad = squad(context);
        Squad.Rally rally = squad.rally();
        if (rally == null) throw new IllegalArgumentException("your squad has no rally point");
        if (!rally.dimension().equals(context.level().dimension().identifier().toString()))
            throw new IllegalArgumentException("the rally point is in another dimension");
        BlockPos point = new BlockPos(rally.x(), rally.y(), rally.z());
        if (!point.closerToCenterThan(actor.position(), MAX_DISTANCE))
            throw new IllegalArgumentException("the rally point is more than " + (int) MAX_DISTANCE + " blocks away; travel there first");
        if (actor.blockPosition().distSqr(point) <= ARRIVAL_DISTANCE_SQR) {
            actor.getNavigation().stop();
            return Outcome.SUCCESS;
        }
        if (!actor.getNavigation().isDone()) return Outcome.RUNNING;
        return actor.getNavigation().moveTo(point.getX() + .5, point.getY(), point.getZ() + .5, MARCH_SPEED) ? Outcome.RUNNING : Outcome.FAILURE;
    }

    /** The actor's own squad. */
    static Squad squad(ActionContext context) {
        var military = context.kingdom().military();
        String name = military.squadOf(context.actor().getUUID().toString());
        if (name == null) throw new IllegalArgumentException("not a member of any squad");
        return military.squads.get(name);
    }
}
