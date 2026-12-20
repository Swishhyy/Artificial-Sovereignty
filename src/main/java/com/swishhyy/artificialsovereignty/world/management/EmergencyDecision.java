package com.swishhyy.artificialsovereignty.world.management;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.management.Emergency;
import com.swishhyy.artificialsovereignty.management.EmergencyField;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;

/** Applies "emergency": declare or end the kingdom-wide emergency and set the automatic trigger. */
public final class EmergencyDecision implements DecisionHandler {
    private static final String DEFAULT_REASON = "declared by the King";

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        EmergencyField.Order order = EmergencyField.parse(value);
        var kingdom = context.kingdom();
        long day = context.day();
        return () -> {
            Emergency emergency = kingdom.management().emergency();
            if (order.auto() != null) emergency.auto = order.auto();
            if (Boolean.TRUE.equals(order.active())) emergency.start(order.reason() == null ? DEFAULT_REASON : order.reason(), false, day);
            if (Boolean.FALSE.equals(order.active())) emergency.end();
            int changed = EmergencyCoordinator.apply(kingdom);
            context.events().append(context.kingId(), "emergency", (emergency.active ? "Emergency " + emergency.summary() : "No emergency")
                + (emergency.auto ? "; automatic trigger on" : "") + "; " + changed + " citizens switched templates");
        };
    }
}
