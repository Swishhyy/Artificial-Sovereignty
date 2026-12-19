package com.swishhyy.artificialsovereignty.world.decision;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Applies "assign": a template plus per-citizen parameter values, validated against declared parameters. */
public final class AssignHandler implements DecisionHandler {
    private record Assignment(CitizenState citizen, String template, Map<String, String> arguments) {}

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        List<Assignment> assignments = new ArrayList<>();
        for (var entry : value.getAsJsonObject().entrySet()) {
            CitizenState citizen = citizen(kingdom, entry.getKey());
            var target = entry.getValue().getAsJsonObject();
            String template = target.get("template").getAsString();
            BehaviorMachine machine = kingdom.templates.get(template);
            if (machine == null)
                throw new IllegalArgumentException("assign: template " + template + " does not exist yet; known: "
                    + kingdom.templates.keySet() + ". Create it in an earlier decision, or use assignments now");
            Map<String, String> arguments = new LinkedHashMap<>();
            if (target.has("args"))
                for (var arg : target.getAsJsonObject("args").entrySet()) arguments.put(arg.getKey(), arg.getValue().getAsString());
            TemplateLifecycle.validateArguments(machine, arguments);
            assignments.add(new Assignment(citizen, template, arguments));
        }
        return () -> {
            for (Assignment assignment : assignments) {
                // A "templates" retire in the same decision may already have removed it.
                if (kingdom.templates.containsKey(assignment.template())) assignment.citizen().assign(assignment.template(), assignment.arguments());
                else context.events().append(context.kingId(), "assignment_skipped",
                    assignment.citizen().uuid + " not assigned: template " + assignment.template() + " was retired");
            }
        };
    }

    private static CitizenState citizen(KingdomState kingdom, String uuid) {
        if (uuid.equals(kingdom.kingUuid)) return kingdom.kingBehavior;
        return kingdom.workers.stream().filter(worker -> uuid.equals(worker.uuid)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("assign: " + uuid + " is not a citizen of your kingdom"));
    }
}
