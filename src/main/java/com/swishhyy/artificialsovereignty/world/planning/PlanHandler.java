package com.swishhyy.artificialsovereignty.world.planning;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.planning.PlanField;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;

/** Applies the King's "plan" field. */
public final class PlanHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        PlanField.Order order = PlanField.order(value);
        long day = context.server().overworld().getGameTime() / 24000L;
        return () -> {
            var before = context.kingdom().plan;
            var after = PlanField.apply(before, order, day);
            context.kingdom().plan = after;
            // New goals and finished plans go to long-term history; ticking off a step stays out of the journal.
            if (after == null) context.events().append(context.kingId(), "plan", "Dropped the plan" + (before == null ? "" : " \"" + before.goal + "\""));
            else if (after != before) context.events().append(context.kingId(), "plan", "New plan: " + after.goal + " - " + String.join("; ", after.steps));
            else if (after.done.stream().allMatch(Boolean::booleanValue)) context.events().append(context.kingId(), "plan", "Plan done: " + after.goal);
        };
    }
}
