package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.WorkReport;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Publishing, rollback and retirement of a kingdom's behavior templates. Keeps workers, reports and
 * version history consistent so no citizen is ever left pointing at a missing template.
 */
public final class TemplateLifecycle {
    private TemplateLifecycle() {}

    /** Makes the graph live and returns its version. A changed graph starts a new report revision and restarts its actors. */
    public static int publish(KingdomState state, BehaviorMachine machine) {
        var history = state.templateHistory();
        BehaviorMachine previous = state.templates.put(machine.id(), machine);
        // Templates from saves made before version history become version 1.
        if (previous != null && history.current(machine.id()) == 0) {
            history.publish(previous);
            // Older saves numbered revisions only in the report; continue from there rather than going backwards.
            WorkReport legacy = state.reports.get(machine.id());
            if (legacy != null) history.continueFrom(machine.id(), legacy.revision());
        }
        int version = history.publish(machine);
        if (previous != null && !previous.equals(machine)) {
            WorkReport report = state.reports.get(machine.id());
            if (report != null) {
                history.summarize(machine.id(), report.revision(), report.totals());
                report.revise(version);
            }
            for (CitizenState actor : actors(state))
                if (machine.id().equals(actor.template)) {
                    // A subroutine that is republished mid-call still returns to its caller.
                    var callers = actor.callStack;
                    actor.assign(machine.id(), declaredOnly(machine, actor.arguments));
                    actor.callStack = callers;
                }
        }
        return version;
    }

    /** Deletes the template, its report and history; its actors become idle. Returns the idled citizens' UUIDs. */
    public static List<String> retire(KingdomState state, String id) {
        state.templates.remove(id);
        state.reports.remove(id);
        state.templateHistory().forget(id);
        List<String> idled = new ArrayList<>();
        for (CitizenState actor : actors(state)) {
            if (!id.equals(actor.template)) continue;
            // A retired subroutine fails back to its caller instead of idling the citizen.
            if (com.swishhyy.artificialsovereignty.world.behavior.CallStack.returnToCaller(actor, false)) continue;
            actor.assign(null);
            idled.add(actor.uuid == null ? "king" : actor.uuid);
        }
        return idled;
    }

    public static WorkReport report(KingdomState state, String id) {
        return state.reports.computeIfAbsent(id, ignored -> new WorkReport(state.templateHistory().current(id)));
    }

    /** Rejects argument names the template does not declare as parameters, or oversized values. */
    public static void validateArguments(BehaviorMachine machine, Map<String, String> arguments) {
        var declared = machine.parametersOrEmpty();
        for (var argument : arguments.entrySet()) {
            if (!declared.containsKey(argument.getKey()))
                throw new IllegalArgumentException("Template " + machine.id() + " has no parameter '" + argument.getKey()
                    + "'; declared: " + declared.keySet());
            if (argument.getValue() == null || argument.getValue().length() > BehaviorMachine.MAX_PARAMETER_LENGTH)
                throw new IllegalArgumentException("Argument '" + argument.getKey() + "' must be text of at most "
                    + BehaviorMachine.MAX_PARAMETER_LENGTH + " characters");
        }
    }

    private static Map<String, String> declaredOnly(BehaviorMachine machine, Map<String, String> arguments) {
        if (arguments == null) return null;
        Map<String, String> kept = new LinkedHashMap<>(arguments);
        kept.keySet().retainAll(machine.parametersOrEmpty().keySet());
        return kept;
    }

    private static List<CitizenState> actors(KingdomState state) {
        List<CitizenState> actors = new ArrayList<>(state.workers);
        if (state.kingBehavior != null) actors.add(state.kingBehavior);
        return actors;
    }
}
