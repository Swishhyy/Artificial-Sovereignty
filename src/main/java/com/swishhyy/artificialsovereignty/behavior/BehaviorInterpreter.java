package com.swishhyy.artificialsovereignty.behavior;

import java.util.Map;
import java.util.Objects;

/** Bounded deterministic execution; action adapters must never run arbitrary scripts or commands. */
public final class BehaviorInterpreter {
    public enum Outcome { SUCCESS, FAILURE, RUNNING }
    public interface ActionAdapter {
        Outcome perform(String primitive, Map<String, String> arguments);
    }

    private final BehaviorMachine machine;
    private String stateName;
    private boolean finished;

    public BehaviorInterpreter(BehaviorMachine machine) {
        this(machine, null);
    }

    public BehaviorInterpreter(BehaviorMachine machine, String savedState) {
        BehaviorMachine.validate(machine);
        this.machine = machine;
        this.stateName = savedState != null && machine.states().containsKey(savedState) ? savedState : machine.initialState();
    }

    public String currentState() { return stateName; }
    public boolean finished() { return finished; }

    /** Run up to the server-defined work budget. RUNNING retains the active state for next tick. */
    public int tick(ActionAdapter adapter, int maxSteps) {
        Objects.requireNonNull(adapter, "adapter");
        if (maxSteps < 1 || maxSteps > 128) throw new IllegalArgumentException("Invalid step budget");
        int steps = 0;
        while (!finished && steps < maxSteps) {
            var state = machine.states().get(stateName);
            Outcome outcome = Objects.requireNonNull(adapter.perform(state.action(),
                state.arguments() == null ? Map.of() : Map.copyOf(state.arguments())));
            steps++;
            if (outcome == Outcome.RUNNING) break;
            String next = outcome == Outcome.SUCCESS ? state.onSuccess() : state.onFailure();
            if (next == null || next.equals("STOP")) {
                finished = true;
            } else {
                stateName = next;
            }
        }
        return steps;
    }
}
