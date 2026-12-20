package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.military.Alert;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.Map;

/**
 * "request_reinforcement": raise the kingdom's alert at the caller's position with the number of permitted
 * hostiles it can see within radius. The alert lasts five minutes; other citizens test it with
 * check_condition condition=alert and walk to it with answer_alert. One live alert per caller.
 */
public final class RequestReinforcementAction implements WorldAction {
    private static final int MIN_RADIUS = 4;
    private static final int MAX_RADIUS = (int) Engagement.SIGHT_RANGE;
    private static final int DEFAULT_RADIUS = 16;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int radius = GuardAction.bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS);
        Villager actor = context.actor();
        int threats = context.level().getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(radius),
            entity -> entity != actor && entity.isAlive() && actor.distanceTo(entity) <= radius && actor.hasLineOfSight(entity)
                && context.mayAttack().test(entity)).size();
        var military = context.kingdom().military();
        military.raise(new Alert(context.citizen().uuid, military.squadOf(context.citizen().uuid), actor.getBlockX(), actor.getBlockY(),
            actor.getBlockZ(), context.level().dimension().identifier().toString(), threats, context.server().overworld().getGameTime()));
        return Outcome.SUCCESS;
    }
}
