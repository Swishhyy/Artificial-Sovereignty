package com.swishhyy.artificialsovereignty.behavior;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LLM-authored data, never executable code. Every state performs at most one allowed primitive.
 * Every field beyond id/initialState/states and action/arguments/onSuccess/onFailure is optional,
 * so templates written before the advanced engine stay valid. The runtime owns survival overrides.
 */
public record BehaviorMachine(String id, String initialState, Map<String, State> states,
                              Map<String, String> parameters, List<Interrupt> interrupts, Integer interruptEveryTicks,
                              @SerializedName("extends") String parent) {
    private static final Gson GSON = new Gson();
    public static final Set<String> PRIMITIVES = PrimitiveCatalog.names();
    public static final String STOP = "STOP";
    public static final int MAX_STATES = 128;
    public static final int MAX_ARGUMENTS = 16;
    public static final int MAX_ARGUMENT_LENGTH = 512;
    public static final int MAX_TRANSITIONS = 8;
    public static final int MAX_INTERRUPTS = 8;
    public static final int MAX_PARAMETERS = 16;
    public static final int MAX_PARAMETER_LENGTH = 128;
    public static final int MAX_RETRIES = 10;
    // Below the runtime's 130-attempt failsafe (130 x 20 game ticks) so the King's timeout fires first.
    public static final int MAX_TIMEOUT_TICKS = 2400;
    public static final int MAX_COOLDOWN_TICKS = 24000;
    public static final int MIN_INTERRUPT_INTERVAL = 20;
    public static final int MAX_INTERRUPT_INTERVAL = 2400;
    public static final int DEFAULT_INTERRUPT_INTERVAL = 100;
    private static final String NAME = "[a-zA-Z0-9_-]{1,64}";
    private static final String PARAMETER_NAME = "[a-zA-Z0-9_]{1,32}";
    /** ${name} reads the worker's variables or parameters; ${dept.name}, ${kingdom.name} and ${task.name} read shared scopes. */
    static final Pattern REFERENCE = Pattern.compile("\\$\\{(?:(dept|kingdom|task)\\.)?([a-zA-Z0-9_]{1,32})}");
    public static final Set<String> MACHINE_FIELDS = Set.of("id", "initialState", "states", "parameters",
        "interrupts", "interruptEveryTicks", "extends");
    private static final Set<String> STATE_FIELDS = Set.of("action", "arguments", "onSuccess", "onFailure",
        "timeoutTicks", "onTimeout", "maxRetries", "cooldownTicks", "transitions");

    /** Numeric options are boxed so omitted ones stay out of saves and recalled designs; null or 0 disables them. */
    public record State(String action, Map<String, String> arguments, String onSuccess, String onFailure,
                        Integer timeoutTicks, String onTimeout, Integer maxRetries, Integer cooldownTicks,
                        List<Transition> transitions) {
        public State(String action, Map<String, String> arguments, String onSuccess, String onFailure) {
            this(action, arguments, onSuccess, onFailure, null, null, null, null, null);
        }

        public int timeout() { return timeoutTicks == null ? 0 : timeoutTicks; }
        public int retryLimit() { return maxRetries == null ? 0 : maxRetries; }
        public int cooldown() { return cooldownTicks == null ? 0 : cooldownTicks; }
    }

    /** Taken on success, in order, when its check_condition-style condition holds. */
    public record Transition(Map<String, String> when, String to) {}

    /** Machine-wide check evaluated periodically in list order; the first that holds jumps to its state. */
    public record Interrupt(Map<String, String> when, String to) {}

    public Map<String, String> parametersOrEmpty() {
        return parameters == null ? Map.of() : parameters;
    }

    public List<Interrupt> interruptsOrEmpty() {
        return interrupts == null ? List.of() : interrupts;
    }

    public int interruptInterval() {
        return interruptEveryTicks == null || interruptEveryTicks == 0 ? DEFAULT_INTERRUPT_INTERVAL : interruptEveryTicks;
    }

    public static BehaviorMachine parse(String json) {
        JsonElement tree = JsonParser.parseString(json);
        if (!tree.isJsonObject())
            throw new IllegalArgumentException("A behavior must be a JSON object, e.g. {\"id\":\"t\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"wait\",\"arguments\":{\"ticks\":\"40\"},\"onSuccess\":\"STOP\"}}}");
        rejectUnknownFields(tree.getAsJsonObject());
        BehaviorMachine machine;
        try {
            machine = GSON.fromJson(tree, BehaviorMachine.class);
        } catch (com.google.gson.JsonParseException wrongType) {
            throw new IllegalArgumentException("Behavior has a field of the wrong type (" + wrongType.getMessage()
                + "); maps such as arguments, parameters and when hold only text values", wrongType);
        }
        if (machine.parent == null) validateForPublish(machine);
        else validateExtension(machine);
        return machine;
    }

    /** A child names its parent with "extends"; the full check runs once it is merged with the parent. */
    private static void validateExtension(BehaviorMachine child) {
        requireId("id", child.id);
        requireId("extends", child.parent);
        if (child.parent.equals(child.id))
            throw new IllegalArgumentException("Behavior field 'extends' must name another template, not itself; e.g. \"extends\":\"base_farmer\"");
        if (child.states != null && child.states.size() > MAX_STATES)
            throw new IllegalArgumentException("Behavior field 'states' allows at most " + MAX_STATES + " states");
    }

    /**
     * Inheritance: the child's states, parameters and interrupts override or add to the parent's; options it
     * omits come from the parent. The result is a complete template that remembers its parent's id.
     */
    public static BehaviorMachine extend(BehaviorMachine parent, BehaviorMachine child) {
        Map<String, State> states = new LinkedHashMap<>(parent.states);
        if (child.states != null) states.putAll(child.states);
        Map<String, String> parameters = new LinkedHashMap<>(parent.parametersOrEmpty());
        if (child.parameters != null) parameters.putAll(child.parameters);
        List<Interrupt> interrupts = new ArrayList<>(child.interruptsOrEmpty());
        for (Interrupt inherited : parent.interruptsOrEmpty()) if (interrupts.size() < MAX_INTERRUPTS) interrupts.add(inherited);
        BehaviorMachine merged = new BehaviorMachine(child.id, child.initialState != null ? child.initialState : parent.initialState,
            states, parameters.isEmpty() ? null : parameters, interrupts.isEmpty() ? null : interrupts,
            child.interruptEveryTicks != null ? child.interruptEveryTicks : parent.interruptEveryTicks, parent.id);
        validateForPublish(merged);
        return merged;
    }

    /** The same graph published under another id, as by the templates field's copy. */
    public BehaviorMachine withId(String newId) {
        BehaviorMachine copy = new BehaviorMachine(newId, initialState, states, parameters, interrupts, interruptEveryTicks, parent);
        validateForPublish(copy);
        return copy;
    }

    private static void requireId(String field, String value) {
        if (value == null || !value.matches(NAME))
            throw new IllegalArgumentException("Behavior field '" + field + "' must be 1-64 letters, digits, '_' or '-', got '" + value
                + "'; e.g. \"" + field + "\":\"collect_wood_v2\"");
    }

    private static void rejectUnknownFields(JsonObject machine) {
        for (String key : machine.keySet())
            if (!MACHINE_FIELDS.contains(key))
                throw new IllegalArgumentException("Behavior has unknown field '" + key + "'; allowed: " + MACHINE_FIELDS);
        if (!machine.has("states") || !machine.get("states").isJsonObject()) return;
        for (var state : machine.getAsJsonObject("states").entrySet()) {
            if (!state.getValue().isJsonObject()) throw new IllegalArgumentException("State '" + state.getKey() + "' must be an object");
            for (String key : state.getValue().getAsJsonObject().keySet())
                if (!STATE_FIELDS.contains(key))
                    throw new IllegalArgumentException("State '" + state.getKey() + "' has unknown field '" + key + "'; allowed: " + STATE_FIELDS);
            var arguments = state.getValue().getAsJsonObject().get("arguments");
            if (arguments != null && arguments.isJsonObject())
                for (var argument : arguments.getAsJsonObject().entrySet())
                    if (!argument.getValue().isJsonPrimitive())
                        throw new IllegalArgumentException("State '" + state.getKey() + "' argument '" + argument.getKey()
                            + "' must be one text, number or boolean value, not a list or object; split coordinates as \"x\":\"10\",\"y\":\"64\",\"z\":\"-3\"");
        }
    }

    /**
     * Structure plus each primitive's and condition's argument rules. Applied to newly published graphs only:
     * saved templates are re-checked at load with {@link #validate}, so rules added later never quarantine them.
     */
    public static void validateForPublish(BehaviorMachine machine) {
        validate(machine);
        for (var entry : machine.states.entrySet()) {
            String where = "State '" + entry.getKey() + "'";
            State state = entry.getValue();
            PrimitiveArguments.check(where + " field 'arguments'", state.action, state.arguments);
            if (state.transitions != null)
                for (int i = 0; i < state.transitions.size(); i++)
                    ConditionCatalog.check(where + " transitions[" + i + "] field 'when'", state.transitions.get(i).when);
        }
        for (int i = 0; i < machine.interruptsOrEmpty().size(); i++)
            ConditionCatalog.check("interrupts[" + i + "] field 'when'", machine.interruptsOrEmpty().get(i).when);
    }

    public static void validate(BehaviorMachine machine) {
        Objects.requireNonNull(machine, "machine");
        requireId("id", machine.id);
        if (machine.parent != null) requireId("extends", machine.parent);
        if (machine.states == null || machine.states.isEmpty() || machine.states.size() > MAX_STATES)
            throw new IllegalArgumentException("Behavior field 'states' must hold 1-" + MAX_STATES
                + " states; e.g. \"states\":{\"rest\":{\"action\":\"wait\",\"arguments\":{\"ticks\":\"40\"},\"onSuccess\":\"STOP\"}}");
        if (machine.initialState == null || !machine.states.containsKey(machine.initialState))
            throw new IllegalArgumentException("Behavior field 'initialState' must name one of its states " + stateNames(machine)
                + ", got '" + machine.initialState + "'");
        validateParameters(machine);
        Set<String> variables = declaredVariables(machine);
        for (var entry : machine.states.entrySet()) validateState(machine, entry.getKey(), entry.getValue(), variables);
        validateInterrupts(machine, variables);
    }

    private static void validateParameters(BehaviorMachine machine) {
        var parameters = machine.parametersOrEmpty();
        if (parameters.size() > MAX_PARAMETERS)
            throw new IllegalArgumentException("Behavior field 'parameters' allows at most " + MAX_PARAMETERS + " entries");
        for (var parameter : parameters.entrySet()) {
            if (parameter.getKey() == null || !parameter.getKey().matches(PARAMETER_NAME))
                throw new IllegalArgumentException("Behavior field 'parameters': name '" + parameter.getKey()
                    + "' must be 1-32 letters, digits or '_'; e.g. \"parameters\":{\"crop\":\"wheat\"}");
            if (parameter.getValue() == null || parameter.getValue().length() > MAX_PARAMETER_LENGTH)
                throw new IllegalArgumentException("Parameter '" + parameter.getKey() + "' default must be text of at most "
                    + MAX_PARAMETER_LENGTH + " characters");
        }
    }

    /** Names a ${...} reference may use: declared parameters plus literal set_var targets. */
    private static Set<String> declaredVariables(BehaviorMachine machine) {
        Set<String> names = new HashSet<>(machine.parametersOrEmpty().keySet());
        for (State state : machine.states.values())
            if (state != null && "set_var".equals(state.action) && state.arguments != null && state.arguments.get("name") != null
                    && "self".equals(state.arguments.getOrDefault("scope", "self")))
                names.add(state.arguments.get("name"));
        return names;
    }

    private static void validateState(BehaviorMachine machine, String name, State state, Set<String> variables) {
        if (name == null || !name.matches(NAME))
            throw new IllegalArgumentException("State name '" + name + "' must be 1-64 letters, digits, '_' or '-'; e.g. \"find_logs\"");
        String where = "State '" + name + "'";
        if (state == null) throw new IllegalArgumentException(where + " is empty; e.g. {\"action\":\"observe\",\"onSuccess\":\"STOP\"}");
        if (!PRIMITIVES.contains(state.action))
            throw new IllegalArgumentException(where + " field 'action': unknown primitive '" + state.action + "'"
                + (com.swishhyy.artificialsovereignty.llm.KingDecision.isField(state.action)
                    ? " ('" + state.action + "' is a decision field: put it at the top level of the decision, not in a job)" : "")
                + "; e.g. \"action\":\"find_block\"; allowed: " + PRIMITIVES);
        validateArguments(where + " field 'arguments'", state.arguments, variables);
        validateTarget(machine, where, "onSuccess", state.onSuccess);
        validateTarget(machine, where, "onFailure", state.onFailure);
        validateTarget(machine, where, "onTimeout", state.onTimeout);
        requireRange(where, "timeoutTicks", state.timeoutTicks, 20, MAX_TIMEOUT_TICKS);
        requireRange(where, "maxRetries", state.maxRetries, 1, MAX_RETRIES);
        requireRange(where, "cooldownTicks", state.cooldownTicks, 20, MAX_COOLDOWN_TICKS);
        if (state.onTimeout != null && state.timeout() == 0)
            throw new IllegalArgumentException(where + " field 'onTimeout' needs 'timeoutTicks' (20-" + MAX_TIMEOUT_TICKS + ")");
        if (state.transitions != null) {
            if (state.transitions.size() > MAX_TRANSITIONS)
                throw new IllegalArgumentException(where + " field 'transitions' allows at most " + MAX_TRANSITIONS + " entries");
            for (int i = 0; i < state.transitions.size(); i++) {
                Transition transition = state.transitions.get(i);
                String item = where + " transitions[" + i + "]";
                if (transition == null) throw new IllegalArgumentException(item + " is empty");
                validateCondition(item + " field 'when'", transition.when, variables);
                validateTarget(machine, item, "to", Objects.requireNonNullElse(transition.to, ""));
            }
        }
    }

    private static void validateInterrupts(BehaviorMachine machine, Set<String> variables) {
        if (machine.interrupts != null && machine.interrupts.size() > MAX_INTERRUPTS)
            throw new IllegalArgumentException("Behavior field 'interrupts' allows at most " + MAX_INTERRUPTS + " entries");
        requireRange("Behavior", "interruptEveryTicks", machine.interruptEveryTicks, MIN_INTERRUPT_INTERVAL, MAX_INTERRUPT_INTERVAL);
        var interrupts = machine.interruptsOrEmpty();
        for (int i = 0; i < interrupts.size(); i++) {
            Interrupt interrupt = interrupts.get(i);
            String item = "interrupts[" + i + "]";
            if (interrupt == null) throw new IllegalArgumentException(item + " is empty");
            validateCondition(item + " field 'when'", interrupt.when, variables);
            if (interrupt.to == null || !machine.states.containsKey(interrupt.to))
                throw new IllegalArgumentException(item + " field 'to' must name one of " + stateNames(machine));
        }
    }

    private static void validateCondition(String where, Map<String, String> condition, Set<String> variables) {
        if (condition == null || !condition.containsKey("condition"))
            throw new IllegalArgumentException(where + " needs check_condition arguments, e.g. {\"condition\":\"hostile_nearby\",\"radius\":\"12\"}"
                + " or {\"condition\":\"var\",\"name\":\"n\",\"equals\":\"x\"}");
        validateArguments(where, condition, variables);
    }

    private static void validateArguments(String where, Map<String, String> arguments, Set<String> variables) {
        if (arguments == null) return;
        if (arguments.size() > MAX_ARGUMENTS)
            throw new IllegalArgumentException(where + " allows at most " + MAX_ARGUMENTS + " entries");
        for (var argument : arguments.entrySet()) {
            if (argument.getKey() == null || argument.getKey().isEmpty() || argument.getKey().length() > 80)
                throw new IllegalArgumentException(where + " key must be 1-80 characters");
            if (argument.getValue() == null || argument.getValue().length() > MAX_ARGUMENT_LENGTH)
                throw new IllegalArgumentException(where + " '" + argument.getKey() + "' must be text of at most " + MAX_ARGUMENT_LENGTH + " characters");
            Matcher reference = REFERENCE.matcher(argument.getValue());
            while (reference.find())
                if (reference.group(1) == null && !variables.contains(reference.group(2)))
                    throw new IllegalArgumentException(where + " '" + argument.getKey() + "' references ${" + reference.group(2)
                        + "}, which is neither a declared parameter nor set by a set_var state; known: " + variables
                        + ". Declare it, e.g. \"parameters\":{\"" + reference.group(2) + "\":\"default\"}, or read a shared scope as ${kingdom."
                        + reference.group(2) + "}");
        }
    }

    private static void validateTarget(BehaviorMachine machine, String where, String field, String target) {
        if (target != null && !target.equals(STOP) && !machine.states.containsKey(target))
            throw new IllegalArgumentException(where + " field '" + field + "': unknown state '" + target
                + "'; allowed: STOP or one of " + stateNames(machine));
    }

    private static void requireRange(String where, String field, Integer value, int min, int max) {
        if (value != null && value != 0 && (value < min || value > max))
            throw new IllegalArgumentException(where + " field '" + field + "' must be a whole number " + min + "-" + max
                + " (omit to disable), got " + value + "; e.g. \"" + field + "\":" + min);
    }

    private static String stateNames(BehaviorMachine machine) {
        var names = machine.states.keySet().stream().limit(24).toList();
        return names + (machine.states.size() > names.size() ? " (+" + (machine.states.size() - names.size()) + " more)" : "");
    }
}
