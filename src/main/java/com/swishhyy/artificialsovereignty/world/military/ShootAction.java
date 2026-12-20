package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.LivingEntity;
import java.util.Map;

/** "shoot": loose one real arrow from the held bow or crossbow at the nearest visible permitted target in range. */
public final class ShootAction implements WorldAction {
    static final int MIN_RANGE = 4;
    static final int DEFAULT_RANGE = 16;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int range = arguments.containsKey("range") ? Integer.parseInt(arguments.get("range")) : DEFAULT_RANGE;
        if (range < MIN_RANGE || range > Engagement.SIGHT_RANGE)
            throw new IllegalArgumentException("range must be " + MIN_RANGE + "-" + (int) Engagement.SIGHT_RANGE);
        com.swishhyy.artificialsovereignty.world.gathering.SelectToolAction.hold(context, Engagement::isRanged);
        if (!Engagement.isRanged(context.actor().getMainHandItem())) throw new IllegalArgumentException("shoot needs a bow or crossbow in hand");
        LivingEntity target = Engagement.nearestTarget(context, context.actor().position(), range, arguments.get("name"));
        return target == null ? Outcome.FAILURE : Engagement.shoot(context, target);
    }
}
