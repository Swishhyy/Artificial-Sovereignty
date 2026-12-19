package com.swishhyy.artificialsovereignty.world.decision;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.TemplateHistory.Version;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import com.swishhyy.artificialsovereignty.world.behavior.TemplateSharing;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Applies "templates": rollback, retirement with safe unassignment, copy, share, adopt and compare. */
public final class TemplatesHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        var templates = value.getAsJsonObject();
        // Resolved now: a "behavior" in the same decision may push the requested version out of history before apply.
        Map<String, Version> rollbacks = new LinkedHashMap<>();
        if (templates.has("rollback"))
            for (var entry : templates.getAsJsonObject("rollback").entrySet()) {
                int version = entry.getValue().getAsInt();
                rollbacks.put(entry.getKey(), new Version(version, kingdom.templateHistory().version(entry.getKey(), version)));
            }
        List<String> retirements = new ArrayList<>();
        if (templates.has("retire"))
            for (JsonElement id : templates.getAsJsonArray("retire")) {
                if (!kingdom.templates.containsKey(id.getAsString()))
                    throw new IllegalArgumentException("templates.retire: unknown template " + id.getAsString() + "; known: " + kingdom.templates.keySet());
                retirements.add(id.getAsString());
            }
        List<BehaviorMachine> published = new ArrayList<>();
        if (templates.has("copy")) published.addAll(TemplateSharing.copies(kingdom, templates.getAsJsonObject("copy")));
        Map<String, BehaviorMachine> adopted = templates.has("adopt") ? TemplateSharing.adoptions(kingdom, templates.getAsJsonObject("adopt")) : Map.of();
        Runnable share = templates.has("share") ? TemplateSharing.share(context, templates.getAsJsonObject("share")) : () -> {};
        List<String> compared = new ArrayList<>();
        if (templates.has("compare")) for (JsonElement id : templates.getAsJsonArray("compare")) compared.add(id.getAsString());
        return () -> {
            rollbacks.forEach((id, kept) -> context.events().append(context.kingId(), "template",
                "Rolled back " + id + " to v" + kept.number() + " as v" + TemplateLifecycle.publish(kingdom, kept.machine())));
            for (String id : retirements)
                context.events().append(context.kingId(), "template_retired",
                    "Retired " + id + "; now idle: " + TemplateLifecycle.retire(kingdom, id));
            for (BehaviorMachine machine : published)
                context.events().append(context.kingId(), "template", "Copied " + machine.id() + " as v" + TemplateLifecycle.publish(kingdom, machine));
            adopted.forEach((offer, machine) -> {
                kingdom.management().sharedTemplates.remove(offer);
                context.events().append(context.kingId(), "template", "Adopted " + offer + " as " + machine.id() + " v" + TemplateLifecycle.publish(kingdom, machine));
            });
            share.run();
            if (!compared.isEmpty()) TemplateSharing.compare(kingdom, compared, context.field("knowledge") != null, context.tick());
        };
    }
}
