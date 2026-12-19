package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.entity.LivingEntity;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Finding and reaching loaded animals the kingdom may work with. */
final class Livestock {
    static final int DEFAULT_RADIUS = 8;
    static final int MAX_RADIUS = 16;
    private static final double TOUCH_DISTANCE = 3;
    private static final double APPROACH_DISTANCE = 2;

    private Livestock() {}

    static int radius(Map<String, String> args) {
        return GatheringSupport.number(args, "radius", DEFAULT_RADIUS, 1, MAX_RADIUS);
    }

    /** Living animals of a type within the radius, nearest first, standing where the kingdom may act. */
    static <T extends LivingEntity> List<T> nearby(ActionContext context, Class<T> type, int radius, Predicate<T> filter) {
        return context.level().getEntitiesOfClass(type, context.actor().getBoundingBox().inflate(radius),
                animal -> animal.isAlive() && animal != context.actor()
                    && context.mayEdit().test(animal.blockPosition()) && filter.test(animal))
            .stream().sorted(Comparator.comparingDouble(context.actor()::distanceToSqr)).toList();
    }

    /** SUCCESS when the animal is within touching distance, otherwise walks toward it. */
    static Outcome reach(ActionContext context, LivingEntity animal) {
        if (context.actor().distanceToSqr(animal) <= TOUCH_DISTANCE * TOUCH_DISTANCE) return Outcome.SUCCESS;
        Outcome approach = GatheringSupport.approach(context, animal.blockPosition(), APPROACH_DISTANCE);
        // Animals wander; arriving near the remembered spot is not yet touching distance.
        return approach == Outcome.SUCCESS ? Outcome.RUNNING : approach;
    }
}
