package com.swishhyy.artificialsovereignty.planning;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** "plan": the King's multi-step plan, kept across reviews. Minecraft-free. */
public final class PlanField implements DecisionField {
    public static final String NAME = "plan";
    public static final int MAX_STEPS = 8;
    public static final int MAX_TEXT = 140;
    private static final Set<String> KEYS = Set.of("goal", "steps", "done", "clear");

    /** goal and steps null mean "keep"; done lists 1-based step numbers now finished. */
    public record Order(boolean clear, String goal, List<String> steps, List<Integer> done) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"goal\":\"bolster defences\",\"steps\":[\"wall\",\"two guards\",\"iron gear\"]} a plan of up to " + MAX_STEPS
            + " steps kept across reviews; {\"done\":[1]} marks steps, {\"clear\":true} drops it.";
    }

    @Override public void validate(JsonElement value) {
        order(value);
    }

    public static Order order(JsonElement value) {
        JsonObject plan = JsonRead.object(value, NAME);
        JsonRead.onlyKeys(plan, KEYS, NAME);
        if (plan.has("clear")) {
            if (plan.size() != 1 || !plan.get("clear").isJsonPrimitive() || !plan.get("clear").getAsJsonPrimitive().isBoolean()
                || !plan.get("clear").getAsBoolean()) throw new IllegalArgumentException("plan clear must be {\"clear\":true} alone");
            return new Order(true, null, null, List.of());
        }
        String goal = plan.has("goal") ? text(plan.get("goal"), "plan.goal") : null;
        List<String> steps = null;
        if (plan.has("steps")) {
            if (!plan.get("steps").isJsonArray() || plan.getAsJsonArray("steps").isEmpty())
                throw new IllegalArgumentException("plan.steps must be a list of 1-" + MAX_STEPS + " short texts");
            // Later steps than fit are dropped: the King plans again long before it reaches them.
            steps = new ArrayList<>();
            for (JsonElement step : plan.getAsJsonArray("steps")) if (steps.size() < MAX_STEPS) steps.add(text(step, "plan.steps"));
        }
        if (steps != null && goal == null) throw new IllegalArgumentException("plan.steps needs a goal with it");
        List<Integer> done = new ArrayList<>();
        if (plan.has("done")) {
            if (!plan.get("done").isJsonArray()) throw new IllegalArgumentException("plan.done must be a list of step numbers, e.g. [1,2]");
            for (JsonElement step : plan.getAsJsonArray("done")) done.add(JsonRead.integer(step, "plan.done", 1, MAX_STEPS));
        }
        if (goal == null && done.isEmpty()) throw new IllegalArgumentException("plan needs a goal and steps, done step numbers, or clear");
        return new Order(false, goal, steps, done);
    }

    private static String text(JsonElement value, String field) {
        if (!JsonRead.isString(value) || value.getAsString().isBlank())
            throw new IllegalArgumentException(field + " needs text of 1-" + MAX_TEXT + " characters");
        return shorten(value.getAsString());
    }

    /** Wordy models overshoot the limit; a long step is cut at a word boundary rather than costing the decision. */
    static String shorten(String text) {
        String clean = text.replaceAll("\\p{Cntrl}", " ").strip();
        if (clean.length() <= MAX_TEXT) return clean;
        int cut = clean.lastIndexOf(' ', MAX_TEXT - 1);
        return clean.substring(0, cut > MAX_TEXT / 2 ? cut : MAX_TEXT - 1).strip() + "\u2026";
    }

    /** Applies an order to the kingdom's plan (null when none) and returns the plan to keep. */
    public static Plan apply(Plan current, Order order, long day) {
        if (order.clear()) return null;
        Plan plan = current;
        if (order.steps() != null || plan == null && order.goal() != null) {
            plan = new Plan();
            plan.setDay = day;
            if (order.steps() != null) plan.steps.addAll(order.steps());
        }
        if (plan == null) return null;
        if (order.goal() != null) plan.goal = order.goal();
        while (plan.done.size() < plan.steps.size()) plan.done.add(false);
        for (int step : order.done()) if (step <= plan.steps.size()) plan.done.set(step - 1, true);
        return plan;
    }
}
