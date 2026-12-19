package com.swishhyy.artificialsovereignty.world.housing;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;

/** Applies the King's "alarm" field. */
public final class AlarmHandler implements DecisionHandler {
    static final long TICKS_PER_MINUTE = 1200;

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        AlarmField.Order order = AlarmField.order(value);
        var record = context.kingdom().housing();
        long now = context.server().overworld().getGameTime();
        return () -> {
            if (order.clear()) record.clearAlarm();
            else record.raiseAlarm(now, order.minutes() * TICKS_PER_MINUTE, "King: " + order.reason());
        };
    }
}
