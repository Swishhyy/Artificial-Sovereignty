package com.swishhyy.artificialsovereignty.world.decision;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Applies "templates": rollback to a kept version and retirement with safe unassignment. */
public final class TemplatesHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        var templates = value.getAsJsonObject();
        Map<String, Integer> rollbacks = new LinkedHashMap<>();
        if (templates.has("rollback"))
            for (var entry : templates.getAsJsonObject("rollback").entrySet()) {
                int version = entry.getValue().getAsInt();
                kingdom.templateHistory().version(entry.getKey(), version);
                rollbacks.put(entry.getKey(), version);
            }
        List<String> retirements = new ArrayList<>();
        if (templates.has("retire"))
            for (JsonElement id : templates.getAsJsonArray("retire")) {
                if (!kingdom.templates.containsKey(id.getAsString()))
                    throw new IllegalArgumentException("templates.retire: unknown template " + id.getAsString() + "; known: " + kingdom.templates.keySet());
                retirements.add(id.getAsString());
            }
        return () -> {
            rollbacks.forEach((id, version) -> context.events().append(context.kingId(), "template",
                "Rolled back " + id + " to v" + version + " as v" + TemplateLifecycle.rollback(kingdom, id, version)));
            for (String id : retirements)
                context.events().append(context.kingId(), "template_retired",
                    "Retired " + id + "; now idle: " + TemplateLifecycle.retire(kingdom, id));
        };
    }
}
