package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Finding and reaching loaded animals the kingdom may work with. */
public final class Livestock {
    public static final int DEFAULT_RADIUS = 8;
    public static final int MAX_RADIUS = 16;
    private static final double TOUCH_DISTANCE = 3;
    private static final double APPROACH_DISTANCE = 2;

    private Livestock() {}

    public static int radius(Map<String, String> args) {
        return GatheringSupport.number(args, "radius", DEFAULT_RADIUS, 1, MAX_RADIUS);
    }

    /** The entity type named by the species argument (e.g. cow). */
    public static EntityType<?> species(Map<String, String> args) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(GatheringSupport.id(args.get("species")))
            .orElseThrow(() -> new IllegalArgumentException("Unknown species " + args.get("species")));
    }

    /** Nobody's pet: not tamed or owned and not given a name, so the kingdom may lure, leash or hunt it. */
    public static boolean unclaimed(LivingEntity animal) {
        return !animal.hasCustomName() && !(animal instanceof OwnableEntity ownable && ownable.getOwnerReference() != null);
    }

    /** Living animals of a type within the radius, nearest first, standing where the kingdom may act. */
    public static <T extends LivingEntity> List<T> nearby(ActionContext context, Class<T> type, int radius, Predicate<T> filter) {
        return context.level().getEntitiesOfClass(type, context.actor().getBoundingBox().inflate(radius),
                animal -> animal.isAlive() && animal != context.actor()
                    && context.mayEdit().test(animal.blockPosition()) && filter.test(animal))
            .stream().sorted(Comparator.comparingDouble(context.actor()::distanceToSqr)).toList();
    }

    /** SUCCESS when the animal is within touching distance, otherwise walks toward it. */
    public static Outcome reach(ActionContext context, LivingEntity animal) {
        if (context.actor().distanceToSqr(animal) <= TOUCH_DISTANCE * TOUCH_DISTANCE) return Outcome.SUCCESS;
        Outcome approach = GatheringSupport.approach(context, animal.blockPosition(), APPROACH_DISTANCE);
        // Animals wander; arriving near the remembered spot is not yet touching distance.
        return approach == Outcome.SUCCESS ? Outcome.RUNNING : approach;
    }
}
