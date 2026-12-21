package com.swishhyy.artificialsovereignty.economy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Works out one basic craft from what is carried, as a player would: any wood's planks do, and planks and sticks are
 * made from carried logs on the way. Counts only; the caller exchanges the real items. Minecraft-free.
 */
public final class CraftPlan {
    public static final List<String> WOODS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak");
    /** The {@link Result#missing()} key for planks of any wood. */
    public static final String PLANKS = "planks";
    public static final int PLANKS_PER_LOG = 4;
    private static final String RECIPE_PLANKS = "oak_planks"; // how the recipe table writes "any planks"
    private static final String STICK = "stick";
    private static final int PLANKS_PER_STICKS = 2, STICKS_PER_CRAFT = 4;

    public record Step(Map<String, Integer> inputs, String output, int count) {}

    /** Steps in order, usable only when nothing is missing. */
    public record Result(List<Step> steps, Map<String, Integer> missing) {}

    private final Map<String, Integer> have;
    private final List<Step> steps = new ArrayList<>();
    private final Map<String, Integer> missing = new TreeMap<>();

    private CraftPlan(Map<String, Integer> carried) {
        have = new HashMap<>(carried);
    }

    /** Plan for one craft of a {@link SurvivalRecipes} item. */
    public static Result of(String item, Map<String, Integer> carried) {
        return new CraftPlan(carried).plan(item, SurvivalRecipes.RECIPES.get(item));
    }

    private Result plan(String item, SurvivalRecipes.Recipe recipe) {
        Map<String, Integer> inputs = new HashMap<>();
        int sticks = recipe.inputs().getOrDefault(STICK, 0);
        while (count(STICK) < sticks) {
            steps.add(new Step(takePlanks(PLANKS_PER_STICKS), STICK, STICKS_PER_CRAFT));
            have.merge(STICK, STICKS_PER_CRAFT, Integer::sum);
        }
        for (var input : recipe.inputs().entrySet()) {
            if (input.getKey().equals(RECIPE_PLANKS)) takePlanks(input.getValue()).forEach((wood, count) -> inputs.merge(wood, count, Integer::sum));
            else {
                if (count(input.getKey()) < input.getValue()) missing.put(input.getKey(), input.getValue() - count(input.getKey()));
                inputs.put(input.getKey(), input.getValue());
            }
        }
        steps.add(new Step(inputs, item, recipe.output()));
        return new Result(List.copyOf(steps), missing);
    }

    private int count(String item) {
        return have.getOrDefault(item, 0);
    }

    private Map<String, Integer> takePlanks(int needed) {
        for (String wood : WOODS)
            while (planks() < needed && count(wood + "_log") > 0) {
                steps.add(new Step(Map.of(wood + "_log", 1), wood + "_planks", PLANKS_PER_LOG));
                have.merge(wood + "_log", -1, Integer::sum);
                have.merge(wood + "_planks", PLANKS_PER_LOG, Integer::sum);
            }
        int shortfall = needed - planks();
        if (shortfall > 0) {
            missing.merge(PLANKS, shortfall, Integer::sum);
            have.merge(RECIPE_PLANKS, shortfall, Integer::sum); // count on, so later needs add to the total
        }
        Map<String, Integer> taken = new HashMap<>();
        for (String wood : WOODS) {
            int use = Math.min(needed, count(wood + "_planks"));
            if (use == 0) continue;
            taken.put(wood + "_planks", use);
            have.merge(wood + "_planks", -use, Integer::sum);
            needed -= use;
        }
        return taken;
    }

    private int planks() {
        return WOODS.stream().mapToInt(wood -> count(wood + "_planks")).sum();
    }
}
