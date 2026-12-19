package com.swishhyy.artificialsovereignty.world.simulation;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.simulation.OfflineRecruitsField;
import com.swishhyy.artificialsovereignty.simulation.UnloadedSimulationSettings;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;

/** Applies "offlineRecruits": replaces the kingdom's standing order for offline recruitment. */
public final class OfflineRecruitsHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        int order = OfflineRecruitsField.parse(value);
        var settings = UnloadedSimulationSettings.active();
        if (order > 0 && !(settings.enabled() && settings.offlineRecruitment()))
            // Not a rejection: the rest of the decision still applies.
            return () -> context.events().append(context.kingId(), "offline_recruit_order",
                "Offline recruitment is disabled by the server administrator; the order was not kept. Recruit while loaded instead.");
        return () -> {
            context.kingdom().simulation().standingRecruits = order;
            context.events().append(context.kingId(), "offline_recruit_order", order == 0
                ? "Cancelled offline recruitment." : "Standing order: up to " + order + " recruitments while unloaded.");
        };
    }
}
