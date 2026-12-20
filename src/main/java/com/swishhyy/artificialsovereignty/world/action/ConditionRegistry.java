package com.swishhyy.artificialsovereignty.world.action;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.farming.FarmConditions;
import com.swishhyy.artificialsovereignty.world.housing.HousingConditions;
import java.util.HashMap;
import java.util.Map;

/**
 * check_condition conditions added after the original core set, keyed by the "condition" argument.
 * Conditions are read-only: they observe the actor's surroundings and never change the world.
 */
public final class ConditionRegistry {
    /** Throws IllegalArgumentException (a false check) for bad arguments. */
    @FunctionalInterface
    public interface Condition {
        boolean test(ActionContext context, Map<String, String> arguments);
    }

    private static final Map<String, Condition> CONDITIONS = new HashMap<>();

    static {
        register("hydrated", FarmConditions::hydrated);
        register("mature", FarmConditions::mature);
        register("night", HousingConditions::night);
        register("time_between", HousingConditions::timeBetween);
        register("alarm", HousingConditions::alarm);
        register("theft", HousingConditions::theft);
        register("hurt_recently", com.swishhyy.artificialsovereignty.world.survival.SurvivalConditions::hurtRecently);
    }

    private ConditionRegistry() {}

    public static java.util.Set<String> names() {
        return java.util.Set.copyOf(CONDITIONS.keySet());
    }

    private static void register(String name, Condition condition) {
        if (CONDITIONS.put(name, condition) != null) throw new IllegalStateException("Duplicate condition " + name);
    }

    /** SUCCESS when the condition holds; bad arguments make it a FAILURE like the core conditions. */
    public static Outcome evaluate(Condition condition, ActionContext context, Map<String, String> arguments) {
        try {
            return condition.test(context, arguments) ? Outcome.SUCCESS : Outcome.FAILURE;
        } catch (IllegalArgumentException invalidArguments) {
            return Outcome.FAILURE;
        }
    }

    /** The extension condition with this name, or null for the core conditions. */
    public static Condition get(String name) {
        return name == null ? null : CONDITIONS.get(name);
    }
}
