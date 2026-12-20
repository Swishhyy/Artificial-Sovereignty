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
        List<String> unknown = new java.util.ArrayList<>();
        for (var entry : value.getAsJsonObject().entrySet()) {
          for (CitizenState citizen : citizens(kingdom, entry.getKey())) {
            var target = entry.getValue().getAsJsonObject();
            String template = target.get("template").getAsString();
            BehaviorMachine machine = com.swishhyy.artificialsovereignty.world.library.LibraryJobs.find(kingdom, template);
            if (machine == null)
                throw new IllegalArgumentException("assign: job " + template + " does not exist; your jobs: "
                    + kingdom.templates.keySet() + ", library jobs: " + com.swishhyy.artificialsovereignty.library.StarterLibrary.active().jobs().keySet()
                    + ". Define it under behavior in this decision, or name a library job");
            Map<String, String> arguments = new LinkedHashMap<>();
            if (target.has("args"))
                for (var arg : target.getAsJsonObject("args").entrySet()) arguments.put(arg.getKey(), arg.getValue().getAsString());
            TemplateLifecycle.validateArguments(machine, arguments);
            assignments.add(new Assignment(citizen, template, arguments));
          }
          if (citizens(kingdom, entry.getKey()).isEmpty())
              unknown.add(entry.getKey().length() > 40 ? entry.getKey().substring(0, 40) : entry.getKey());
        }
        return () -> {
            if (!unknown.isEmpty()) context.events().append(context.kingId(), "decision_note", "assign skipped " + unknown
                + ": keys must be a citizen's UUID or name from your observation, king for yourself, or all for every citizen");
            for (Assignment assignment : assignments) {
                // A "templates" retire in the same decision may already have removed it.
                if (com.swishhyy.artificialsovereignty.world.library.LibraryJobs.ensure(kingdom, assignment.template(),
                        (category, text) -> context.events().append(context.kingId(), category, text)))
                    assignment.citizen().assign(assignment.template(), assignment.arguments());
                else context.events().append(context.kingId(), "assignment_skipped",
                    assignment.citizen().uuid + " not assigned: template " + assignment.template() + " was retired");
            }
        };
    }

    /** Keys a King uses for itself instead of its UUID. */
    private static final java.util.Set<String> SELF = java.util.Set.of("king", "self", "me", "myself");

    /** Keys that mean every citizen (not the King). */
    private static final java.util.Set<String> EVERYONE = java.util.Set.of("all", "everyone", "citizens", "workers");

    /** The citizens a key names: a UUID, a personal name (any case), the King's own keys, or every citizen. */
    public static List<CitizenState> citizens(KingdomState kingdom, String key) {
        String lower = key.toLowerCase(java.util.Locale.ROOT);
        boolean ownName = kingdom.kingUuid != null && com.swishhyy.artificialsovereignty.world.identity.KingNames.of(kingdom).equalsIgnoreCase(key);
        if (key.equals(kingdom.kingUuid) || SELF.contains(lower) || ownName) return kingdom.kingBehavior == null ? List.of() : List.of(kingdom.kingBehavior);
        if (EVERYONE.contains(lower)) return List.copyOf(kingdom.workers);
        return kingdom.workers.stream().filter(worker -> key.equals(worker.uuid)
            || com.swishhyy.artificialsovereignty.identity.PersonalNames.of(worker.uuid, worker.givenName).equalsIgnoreCase(key)).toList();
    }
}
