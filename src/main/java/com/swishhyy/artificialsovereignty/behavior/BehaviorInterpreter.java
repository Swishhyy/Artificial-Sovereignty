package com.swishhyy.artificialsovereignty.behavior;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine.Interrupt;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine.State;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine.Transition;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;

/**
 * Bounded deterministic execution; action adapters must never run arbitrary scripts or commands.
 * Time is measured in game ticks supplied by the caller. Timeout, retry, cooldown and loop bookkeeping is
 * transient: after a server restart a worker resumes its saved state with fresh counters.
 */
public final class BehaviorInterpreter {
    public enum Outcome { SUCCESS, FAILURE, RUNNING }

    @FunctionalInterface
    public interface ActionAdapter {
        Outcome perform(String primitive, Map<String, String> arguments);

        /** Read-only probe used by interrupts and transitions; implementations must not count it as an attempt. */
        default boolean check(Map<String, String> condition) {
            return perform("check_condition", condition) == Outcome.SUCCESS;
        }

        /** A shared value: scope dept or kingdom (variables) or task (the held task's id and args); null when unset. */
        default String shared(String scope, String name) {
            return null;
        }
    }

    /** Game ticks between scheduler calls; assumed by the clock-less {@link #tick(ActionAdapter, int)}. */
    public static final int SCHEDULER_INTERVAL = 20;
    public static final int MAX_STEPS = 128;
    private static final int MAX_PENDING_NOTICES = 8;
    private static final long UNSET = Long.MIN_VALUE;
    /** A cycle of instant failures is throttled at once and stops the worker after this many game ticks. */
    public static final int ZERO_PROGRESS_STOP_TICKS = 6000;

    private final BehaviorMachine machine;
    private final Blackboard variables;
    private final Map<String, String> bindings;
    private final Map<String, Long> cooldownUntil = new HashMap<>();
    private final Set<String> instantFailures = new LinkedHashSet<>();
    private final List<String> notices = new ArrayList<>();
    private String stateName;
    private boolean finished;
    private boolean endedInSuccess;
    private String stopReason;
    private long lastTick = UNSET;
    private long lastInterruptCheck = UNSET;
    private long lapStartedAt = UNSET;
    private long enteredAt = UNSET;
    private long blockedSince = UNSET;
    private long zeroProgressSince = UNSET;
    private long entries;
    private int attempts;
    private int retries;
    private boolean choosingTransition;
    private int nextTransition;

    public BehaviorInterpreter(BehaviorMachine machine) {
        this(machine, null);
    }

    public BehaviorInterpreter(BehaviorMachine machine, String savedState) {
        this(machine, savedState, new Blackboard(), Map.of());
    }

    /** @param arguments per-assignment parameter values; undeclared names are ignored. */
    public BehaviorInterpreter(BehaviorMachine machine, String savedState, Blackboard variables, Map<String, String> arguments) {
        BehaviorMachine.validate(machine);
        this.machine = machine;
        this.variables = Objects.requireNonNull(variables, "variables");
        this.bindings = new HashMap<>(machine.parametersOrEmpty());
        if (arguments != null) arguments.forEach((name, value) -> bindings.replace(name, value));
        String saved = savedState;
        if (saved != null && saved.endsWith(CHOOSING_SUFFIX)) {
            saved = saved.substring(0, saved.length() - CHOOSING_SUFFIX.length());
            // The state's action already succeeded before the save; only its transitions remain to be chosen.
            choosingTransition = machine.states().containsKey(saved);
            nextTransition = 0;
        }
        this.stateName = saved != null && machine.states().containsKey(saved) ? saved : machine.initialState();
    }

    public String currentState() { return stateName; }

    /** Marks a saved state whose action succeeded but whose transitions were not yet chosen. */
    private static final String CHOOSING_SUFFIX = "@choosing";

    /** What to persist so a restart neither repeats a completed action nor skips its transitions. */
    public String resumeToken() { return choosingTransition ? stateName + CHOOSING_SUFFIX : stateName; }
    public boolean finished() { return finished; }
    /** Why the engine stopped the worker, or null when it finished normally. */
    public String stopReason() { return stopReason; }
    /** True when the worker reached STOP through a success, as a subroutine reports to its caller. */
    public boolean endedInSuccess() { return finished && stopReason == null && endedInSuccess; }
    /** Increments on every state entry, including retries and self-transitions. */
    public long entries() { return entries; }

    /** Explanations (timeouts, unresolved variables) since the last call. */
    public List<String> drainNotices() {
        List<String> drained = List.copyOf(notices);
        notices.clear();
        return drained;
    }

    public int tick(ActionAdapter adapter, int maxSteps) {
        return tick(adapter, maxSteps, lastTick == UNSET ? 0 : lastTick + SCHEDULER_INTERVAL, null);
    }

    /**
     * Run up to the server-defined work budget. Actions and world condition checks each cost one step.
     * RUNNING, a retry or a cooldown keeps the worker in its state until a later tick.
     */
    public int tick(ActionAdapter adapter, int maxSteps, long now, WorkReport report) {
        Objects.requireNonNull(adapter, "adapter");
        if (maxSteps < 1 || maxSteps > MAX_STEPS) throw new IllegalArgumentException("Invalid step budget");
        lastTick = now;
        if (finished) return 0;
        if (lapStartedAt == UNSET) lapStartedAt = now;
        int steps = checkInterrupts(adapter, maxSteps, now);
        while (!finished && steps < maxSteps) {
            State state = machine.states().get(stateName);
            if (choosingTransition) {
                int remaining = maxSteps - steps;
                int used = chooseTransition(adapter, state, remaining, now, report);
                steps += used;
                if (choosingTransition) break;
                continue;
            }
            Long until = cooldownUntil.get(stateName);
            if (until != null && now < until) {
                waited(now, report);
                progressed();
                break;
            }
            if (enteredAt == UNSET) {
                enteredAt = now;
            } else if (state.timeout() > 0 && now - enteredAt >= state.timeout()) {
                String next = state.onTimeout() != null ? state.onTimeout() : state.onFailure();
                if (report != null) report.recordTimeout(stateName);
                notice("State '" + stateName + "' timed out after " + state.timeout() + " ticks; next " + Objects.requireNonNullElse(next, BehaviorMachine.STOP));
                progressed();
                enter(next, now);
                continue;
            }
            boolean firstAttempt = attempts == 0;
            Outcome outcome = performState(adapter, state, report);
            steps++;
            attempts++;
            if (report != null) report.record(stateName, outcome);
            if (outcome == Outcome.RUNNING && "wait".equals(state.action())) waited(now, report);
            else blockedSince = UNSET;
            if (outcome == Outcome.RUNNING) {
                progressed();
                break;
            }
            if (outcome == Outcome.SUCCESS) {
                progressed();
                if (state.transitions() != null && !state.transitions().isEmpty()) {
                    choosingTransition = true;
                    nextTransition = 0;
                } else {
                    succeed(state.onSuccess(), now, report);
                }
                continue;
            }
            if (retries < state.retryLimit()) {
                retries++;
                restartState();
                break;
            }
            if (firstAttempt && !instantFailures.add(stateName)) {
                if (zeroProgressSince == UNSET) zeroProgressSince = now;
                if (now - zeroProgressSince >= ZERO_PROGRESS_STOP_TICKS) {
                    stop("Stopped: states " + instantFailures + " failed instantly in a cycle for " + ZERO_PROGRESS_STOP_TICKS
                        + " ticks without progress. Add a wait state, cooldownTicks or a different onFailure.");
                    break;
                }
                // Throttle the loop to one lap per scheduler tick; the world may still change (e.g. a trader arriving).
                enter(state.onFailure(), now);
                break;
            }
            enter(state.onFailure(), now);
        }
        return steps;
    }

    private Outcome performState(ActionAdapter adapter, State state, WorkReport report) {
        try {
            Map<String, String> arguments = substitute(state.arguments(), adapter);
            if ("check_condition".equals(state.action()) && isVariableCondition(arguments))
                return variableHolds(arguments, adapter) ? Outcome.SUCCESS : Outcome.FAILURE;
            return Objects.requireNonNull(adapter.perform(state.action(), arguments), "outcome");
        } catch (IllegalArgumentException invalid) {
            notice("State '" + stateName + "': " + invalid.getMessage());
            if (report != null) report.recordFailureReason(stateName, invalid.getMessage());
            return Outcome.FAILURE;
        }
    }

    /** Returns steps used; leaves {@code choosingTransition} set when the budget ran out mid-evaluation. */
    private int chooseTransition(ActionAdapter adapter, State state, int budget, long now, WorkReport report) {
        int used = 0;
        List<Transition> transitions = state.transitions();
        while (nextTransition < transitions.size()) {
            Transition transition = transitions.get(nextTransition);
            if (!isVariableCondition(transition.when())) {
                if (used >= budget) return used;
                used++;
            }
            if (holds(adapter, transition.when())) {
                succeed(transition.to(), now, report);
                return used;
            }
            nextTransition++;
        }
        succeed(state.onSuccess(), now, report);
        return used;
    }

    private int checkInterrupts(ActionAdapter adapter, int budget, long now) {
        List<Interrupt> interrupts = machine.interruptsOrEmpty();
        if (interrupts.isEmpty() || (lastInterruptCheck != UNSET && now - lastInterruptCheck < machine.interruptInterval())) return 0;
        lastInterruptCheck = now;
        int used = 0;
        // List order is priority: a holding interrupt whose target is already running keeps it and blocks lower ones.
        for (Interrupt interrupt : interrupts) {
            if (!isVariableCondition(interrupt.when())) {
                if (used >= budget) break;
                used++;
            }
            if (holds(adapter, interrupt.when())) {
                if (!interrupt.to().equals(stateName)) {
                    progressed();
                    enter(interrupt.to(), now);
                }
                break;
            }
        }
        return used;
    }

    private boolean holds(ActionAdapter adapter, Map<String, String> condition) {
        try {
            Map<String, String> arguments = substitute(condition, adapter);
            return isVariableCondition(arguments) ? variableHolds(arguments, adapter) : adapter.check(arguments);
        } catch (IllegalArgumentException invalid) {
            notice("Condition in state '" + stateName + "': " + invalid.getMessage());
            return false;
        }
    }

    private static boolean isVariableCondition(Map<String, String> condition) {
        return "var".equals(condition.get("condition"));
    }

    /**
     * condition=var: name plus equals (text) or at_least (integer); with neither it tests that the name has a value.
     * scope=department or kingdom reads the shared variables instead of the worker's own.
     */
    private boolean variableHolds(Map<String, String> condition, ActionAdapter adapter) {
        String scope = condition.getOrDefault("scope", "self");
        String value = switch (scope) {
            case "self" -> lookup(condition.get("name"));
            case "department" -> adapter.shared("dept", condition.get("name"));
            case "kingdom" -> adapter.shared("kingdom", condition.get("name"));
            default -> throw new IllegalArgumentException("condition var scope must be self, department or kingdom, got '" + scope + "'");
        };
        if (condition.containsKey("equals")) return condition.get("equals").equals(value);
        if (condition.containsKey("at_least")) {
            long actual = Blackboard.number(value, Long.MIN_VALUE);
            return actual != Long.MIN_VALUE && actual >= Blackboard.number(condition.get("at_least"), Long.MAX_VALUE);
        }
        return value != null;
    }

    /** Variables shadow parameters of the same name. */
    private String lookup(String name) {
        String value = variables.get(name);
        return value != null ? value : bindings.get(name);
    }

    private Map<String, String> substitute(Map<String, String> arguments, ActionAdapter adapter) {
        if (arguments == null || arguments.isEmpty()) return Map.of();
        Map<String, String> result = new LinkedHashMap<>();
        for (var argument : arguments.entrySet()) {
            String value = BehaviorMachine.REFERENCE.matcher(argument.getValue()).replaceAll(reference -> {
                String scope = reference.group(1);
                String resolved = scope == null ? lookup(reference.group(2)) : adapter.shared(scope, reference.group(2));
                if (resolved == null)
                    throw new IllegalArgumentException(reference.group() + " has no value; " + (scope == null
                        ? "set it with set_var or pass it in assign args"
                        : scope.equals("task") ? "claim a task first (task.id or one of its args)"
                        : "set it with set_var scope=" + (scope.equals("dept") ? "department" : scope)));
                return Matcher.quoteReplacement(resolved);
            });
            if (value.length() > BehaviorMachine.MAX_ARGUMENT_LENGTH)
                throw new IllegalArgumentException("argument '" + argument.getKey() + "' exceeds " + BehaviorMachine.MAX_ARGUMENT_LENGTH + " characters after substitution");
            result.put(argument.getKey(), value);
        }
        return Map.copyOf(result);
    }

    /** A success leading to STOP or back to the initial state completes one lap of the template. */
    private void succeed(String next, long now, WorkReport report) {
        if (report != null && (next == null || next.equals(BehaviorMachine.STOP) || next.equals(machine.initialState()))) {
            report.recordCompletion(now - lapStartedAt);
            lapStartedAt = now;
        }
        enter(next, now);
        endedInSuccess = true;
    }

    private void enter(String next, long now) {
        int cooldown = machine.states().get(stateName).cooldown();
        if (cooldown > 0) cooldownUntil.put(stateName, now + cooldown);
        retries = 0;
        endedInSuccess = false;
        restartState();
        if (next == null || next.equals(BehaviorMachine.STOP)) finished = true;
        else stateName = next;
    }

    private void restartState() {
        entries++;
        attempts = 0;
        enteredAt = UNSET;
        choosingTransition = false;
        nextTransition = 0;
    }

    private void progressed() {
        instantFailures.clear();
        zeroProgressSince = UNSET;
    }

    /** Counts time between consecutive ticks spent in a cooldown or a wait action. */
    private void waited(long now, WorkReport report) {
        if (blockedSince != UNSET && report != null) report.recordWaiting(now - blockedSince);
        blockedSince = now;
    }

    private void stop(String reason) {
        finished = true;
        stopReason = reason;
    }

    private void notice(String text) {
        if (notices.size() < MAX_PENDING_NOTICES) notices.add(text);
    }
}
