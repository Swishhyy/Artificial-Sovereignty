package com.swishhyy.artificialsovereignty.behavior;

import com.google.gson.Gson;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * LLM-authored data, never executable code. Every state performs at most one allowed primitive.
 * Transitions occur only on primitive success/failure; the runtime owns survival overrides.
 */
public record BehaviorMachine(String id, String initialState, Map<String, State> states) {
    private static final Gson GSON = new Gson();
    public static final Set<String> PRIMITIVES = Set.of(
        "move_to", "observe", "find_block", "mine_block", "place_block", "craft",
        "attack", "interact", "transfer_items", "equip", "eat", "sleep",
        "send_message", "wait", "check_condition", "collect_items", "delegate", "build", "unequip", "trade", "harvest", "furnace"
    );

    public record State(String action, Map<String, String> arguments,
                        String onSuccess, String onFailure) {}

    public static BehaviorMachine parse(String json) {
        BehaviorMachine machine = GSON.fromJson(json, BehaviorMachine.class);
        validate(machine);
        return machine;
    }

    public static void validate(BehaviorMachine machine) {
        Objects.requireNonNull(machine, "machine");
        if (machine.id == null || !machine.id.matches("[a-zA-Z0-9_-]{1,64}")) {
            throw new IllegalArgumentException("Invalid behavior ID");
        }
        if (machine.states == null || machine.states.isEmpty() || machine.states.size() > 128) {
            throw new IllegalArgumentException("A behavior must have 1–128 states");
        }
        if (machine.initialState == null || !machine.states.containsKey(machine.initialState)) {
            throw new IllegalArgumentException("Initial state is missing");
        }
        for (var entry : machine.states.entrySet()) {
            String name = entry.getKey();
            State state = entry.getValue();
            if (name == null || !name.matches("[a-zA-Z0-9_-]{1,64}") || state == null
                    || !PRIMITIVES.contains(state.action)) {
                throw new IllegalArgumentException("Invalid state or action: " + name);
            }
            if (state.arguments != null && (state.arguments.size() > 16
                    || state.arguments.keySet().stream().anyMatch(k -> k == null || k.length() > 80)
                    || state.arguments.values().stream().anyMatch(v -> v == null || v.length() > 512))) {
                throw new IllegalArgumentException("Invalid arguments for " + name);
            }
            for (String next : new String[] {state.onSuccess, state.onFailure}) {
                if (next != null && !next.equals("STOP") && !machine.states.containsKey(next)) {
                    throw new IllegalArgumentException("Unknown transition " + next + " from " + name);
                }
            }
        }
    }
}
