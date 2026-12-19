package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.LivingEntity;
import java.util.Map;

/** "attack": approach the nearest visible permitted target (optionally by name) and land one melee blow. */
public final class AttackAction implements WorldAction {
    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        LivingEntity target = Engagement.nearestTarget(context, context.actor().position(), Engagement.SIGHT_RANGE, arguments.get("name"));
        return target == null ? Outcome.FAILURE : Engagement.strike(context, target);
    }
}
