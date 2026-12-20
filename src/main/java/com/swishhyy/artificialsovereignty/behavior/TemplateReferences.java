package com.swishhyy.artificialsovereignty.behavior;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Publish-time checks of the templates a graph names in call and delegate states: each literal target must
 * exist (or be published in the same step), and subroutine calls must never form a cycle, however indirect.
 */
public final class TemplateReferences {
    private TemplateReferences() {}

    /** @param templates the kingdom's live templates; {@code machine} is checked as if it replaced its id */
    public static void check(BehaviorMachine machine, Map<String, BehaviorMachine> templates) {
        for (var entry : machine.states().entrySet()) {
            String action = entry.getValue().action();
            if (!action.equals("call") && !action.equals("delegate")) continue;
            String target = literalTemplate(entry.getValue());
            if (target != null && !target.equals(machine.id()) && !templates.containsKey(target))
                throw new IllegalArgumentException("State '" + entry.getKey() + "' field 'arguments' 'template': " + action + " names template '"
                    + target + "', which does not exist; publish it first, e.g. in an earlier decision. Known: " + templates.keySet());
        }
        visit(machine.id(), machine, templates, new ArrayList<>(), new HashSet<>());
    }

    private static void visit(String id, BehaviorMachine machine, Map<String, BehaviorMachine> templates, List<String> path, Set<String> done) {
        if (done.contains(id)) return;
        if (path.contains(id)) {
            List<String> cycle = new ArrayList<>(path.subList(path.indexOf(id), path.size()));
            cycle.add(id);
            throw new IllegalArgumentException("Behavior '" + machine.id() + "': call states form a cycle " + String.join(" -> ", cycle)
                + "; a subroutine may not call itself, directly or through others");
        }
        BehaviorMachine current = id.equals(machine.id()) ? machine : templates.get(id);
        if (current == null) return;
        path.add(id);
        for (String callee : calls(current)) visit(callee, machine, templates, path, done);
        path.removeLast();
        done.add(id);
    }

    /** Literal template ids the graph calls as subroutines. */
    public static Set<String> calls(BehaviorMachine machine) {
        Set<String> callees = new HashSet<>();
        for (BehaviorMachine.State state : machine.states().values())
            if (state != null && "call".equals(state.action()) && literalTemplate(state) != null) callees.add(literalTemplate(state));
        return callees;
    }

    private static String literalTemplate(BehaviorMachine.State state) {
        String target = state.arguments() == null ? null : state.arguments().get("template");
        return target == null || !ArgumentRule.literal(target) ? null : target;
    }
}
