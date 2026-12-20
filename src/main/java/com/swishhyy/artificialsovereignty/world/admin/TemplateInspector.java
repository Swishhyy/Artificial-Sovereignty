package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.TemplateHistory;
import com.swishhyy.artificialsovereignty.behavior.WorkReport;
import com.swishhyy.artificialsovereignty.network.AdminView.Row;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * One template's graph for the panel: an overview with validation diagnostics, one row per state
 * (reachable states first, in breadth-first order from the initial state) with its outgoing edges,
 * live worker counts and failures, then the kept previous revisions and how they differ.
 */
public final class TemplateInspector {
    /** Row field holding the outgoing edges as {@code label:target} pairs, which the client draws. */
    public static final String EDGES = "next";
    public static final String OVERVIEW_ID = "";
    /** Overview field holding the template's total number of states. */
    public static final String STATES = "states";
    static final String NOT_RUNNING = "not running";

    private TemplateInspector() {}

    /** Rows of the template's graph, or a single explanatory row when the kingdom has no such template. */
    public static List<Row> rows(KingdomState kingdom, String id) {
        BehaviorMachine machine = kingdom.templates.get(id);
        if (machine == null) return List.of(AdminSnapshotBuilder.row(OVERVIEW_ID, "No template " + id, Map.of(), Map.of()));
        WorkReport report = kingdom.reports.get(id);
        Map<String, Integer> active = activeStates(kingdom.workers, id);
        List<String> order = order(machine);
        List<Row> rows = new ArrayList<>();
        rows.add(overview(kingdom, machine, report, active, order));
        for (String state : order) rows.add(state(machine, state, active, report));
        for (TemplateHistory.Version version : kingdom.templateHistory().versions(id))
            if (!version.machine().equals(machine)) rows.add(previous(version, machine));
        return rows;
    }

    private static Row overview(KingdomState kingdom, BehaviorMachine machine, WorkReport report,
                                Map<String, Integer> active, List<String> order) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("live version", Integer.toString(kingdom.templateHistory().current(machine.id())));
        fields.put("initial state", machine.initialState());
        fields.put(STATES, Integer.toString(machine.states().size()));
        fields.put("workers by state", active.isEmpty() ? "none assigned" : AdminText.pairs(active));
        fields.put("report", report == null ? "no report yet" : report.summary());
        fields.put("validation", diagnostics(machine, order));
        if (!machine.parametersOrEmpty().isEmpty()) fields.put("parameters", AdminText.pairs(machine.parametersOrEmpty()));
        if (!machine.interruptsOrEmpty().isEmpty()) fields.put("interrupts every " + machine.interruptInterval() + "t",
            machine.interruptsOrEmpty().stream().map(i -> i.when() + " -> " + i.to()).collect(Collectors.joining("; ")));
        return AdminSnapshotBuilder.row(OVERVIEW_ID, "Template " + machine.id(), fields, Map.of());
    }

    /** "valid" or the rule the stored template now breaks, plus states nothing can reach. */
    static String diagnostics(BehaviorMachine machine, List<String> order) {
        String validity;
        try {
            BehaviorMachine.validate(machine);
            validity = "valid";
        } catch (IllegalArgumentException invalid) {
            validity = "invalid: " + invalid.getMessage();
        }
        Set<String> reachable = reachable(machine);
        List<String> unreachable = order.stream().filter(state -> !reachable.contains(state)).toList();
        return unreachable.isEmpty() ? validity : validity + "; unreachable states: " + unreachable;
    }

    private static Row state(BehaviorMachine machine, String name, Map<String, Integer> active, WorkReport report) {
        BehaviorMachine.State state = machine.states().get(name);
        var fields = new LinkedHashMap<String, String>();
        fields.put("action", state.action() + (state.arguments() == null || state.arguments().isEmpty() ? "" : " " + state.arguments()));
        fields.put(EDGES, edges(state).entrySet().stream().map(e -> e.getKey() + ":" + e.getValue()).collect(Collectors.joining(", ")));
        if (state.transitions() != null && !state.transitions().isEmpty())
            fields.put("transitions", state.transitions().stream().map(t -> t.when() + " -> " + t.to()).collect(Collectors.joining("; ")));
        if (state.timeout() > 0) fields.put("timeout", state.timeout() + "t");
        if (state.retryLimit() > 0) fields.put("retries", Integer.toString(state.retryLimit()));
        if (state.cooldown() > 0) fields.put("cooldown", state.cooldown() + "t");
        fields.put("workers here", Integer.toString(active.getOrDefault(name, 0)));
        long failures = report == null ? 0 : report.failedStates().getOrDefault(name, 0L);
        if (failures > 0) fields.put("failures this revision", Long.toString(failures));
        String title = name + (name.equals(machine.initialState()) ? " (initial)" : "");
        return AdminSnapshotBuilder.row(name, title, fields, Map.of());
    }

    /** Outgoing edges by label; transition edges are numbered in evaluation order. */
    static Map<String, String> edges(BehaviorMachine.State state) {
        var edges = new LinkedHashMap<String, String>();
        if (state.transitions() != null)
            for (int i = 0; i < state.transitions().size(); i++) edges.put("when" + (i + 1), state.transitions().get(i).to());
        edges.put("success", state.onSuccess());
        edges.put("failure", state.onFailure());
        if (state.onTimeout() != null) edges.put("timeout", state.onTimeout());
        edges.values().removeIf(target -> target == null || target.isEmpty());
        return edges;
    }

    private static Row previous(TemplateHistory.Version version, BehaviorMachine live) {
        BehaviorMachine old = version.machine();
        var changed = new TreeMap<String, String>();
        for (String state : old.states().keySet())
            if (!live.states().containsKey(state)) changed.put(state, "removed since");
            else if (!old.states().get(state).equals(live.states().get(state))) changed.put(state, "changed since");
        for (String state : live.states().keySet()) if (!old.states().containsKey(state)) changed.put(state, "added since");
        var fields = new LinkedHashMap<String, String>();
        fields.put("states", Integer.toString(old.states().size()));
        fields.put("initial state", old.initialState());
        fields.put("compared with live", changed.isEmpty() ? "same states; other options differ" : AdminText.pairs(changed));
        return AdminSnapshotBuilder.row("v" + version.number(), "Previous version " + version.number(), fields, Map.of());
    }

    /** Workers on the template by the state their running interpreter is in; others count as not running. */
    static Map<String, Integer> activeStates(List<CitizenState> workers, String id) {
        var counts = new TreeMap<String, Integer>();
        for (CitizenState worker : workers) {
            if (!id.equals(worker.template)) continue;
            String state = worker.completed ? "stopped" : worker.interpreter == null ? NOT_RUNNING : worker.interpreter.currentState();
            counts.merge(state, 1, Integer::sum);
        }
        return counts;
    }

    /** Reachable states in breadth-first order, then the rest by name. */
    static List<String> order(BehaviorMachine machine) {
        var ordered = new LinkedHashSet<String>(bfs(machine, List.of(machine.initialState())));
        machine.interruptsOrEmpty().forEach(i -> ordered.addAll(bfs(machine, List.of(i.to()))));
        machine.states().keySet().stream().sorted().forEach(ordered::add);
        return List.copyOf(ordered);
    }

    private static Set<String> reachable(BehaviorMachine machine) {
        var roots = new ArrayList<String>();
        roots.add(machine.initialState());
        machine.interruptsOrEmpty().forEach(i -> roots.add(i.to()));
        return new LinkedHashSet<>(bfs(machine, roots));
    }

    private static List<String> bfs(BehaviorMachine machine, List<String> roots) {
        var seen = new LinkedHashSet<String>();
        var queue = new ArrayDeque<String>();
        for (String root : roots) if (machine.states().containsKey(root) && seen.add(root)) queue.add(root);
        while (!queue.isEmpty())
            for (String target : edges(machine.states().get(queue.poll())).values())
                if (machine.states().containsKey(target) && seen.add(target)) queue.add(target);
        return List.copyOf(seen);
    }
}
