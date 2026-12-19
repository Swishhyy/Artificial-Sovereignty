package com.swishhyy.artificialsovereignty.behavior;

import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded variables written by set_var and read through ${name} or condition=var: per worker, department or kingdom. */
public final class Blackboard {
    public static final int MAX_VARIABLES = 16;
    public static final int MAX_VALUE_LENGTH = 128;
    public static final int MAX_ADD = 1000;
    private static final String NAME = "[a-zA-Z0-9_]{1,32}";

    private Map<String, String> values = new LinkedHashMap<>();

    public String get(String name) {
        return values == null ? null : values.get(name);
    }

    /** Applies set_var arguments: name plus exactly one of value (text) or add (integer delta). */
    public void apply(Map<String, String> arguments) {
        apply(arguments, MAX_VARIABLES);
    }

    /** As {@link #apply(Map)} with a different capacity, for shared department and kingdom variables. */
    public void apply(Map<String, String> arguments, int maxVariables) {
        String name = arguments.get("name");
        if (name == null || !name.matches(NAME))
            throw new IllegalArgumentException("set_var name must be 1-32 letters, digits or '_', got '" + name + "'; e.g. {\"name\":\"loads\",\"add\":\"1\"}");
        boolean hasValue = arguments.containsKey("value");
        if (hasValue == arguments.containsKey("add"))
            throw new IllegalArgumentException("set_var needs exactly one of value or add; e.g. {\"name\":\"site\",\"value\":\"north\"}");
        set(name, hasValue ? arguments.get("value") : Long.toString(number(get(name), 0) + add(arguments.get("add"))), maxVariables);
    }

    private void set(String name, String value, int maxVariables) {
        if (value == null || value.length() > MAX_VALUE_LENGTH)
            throw new IllegalArgumentException("set_var value must be at most " + MAX_VALUE_LENGTH + " characters");
        if (values == null) values = new LinkedHashMap<>();
        if (!values.containsKey(name) && values.size() >= maxVariables)
            throw new IllegalArgumentException("set_var: this scope already holds " + maxVariables + " variables; reuse an existing name: " + values.keySet());
        values.put(name, value);
    }

    public boolean isEmpty() {
        return values == null || values.isEmpty();
    }

    private static long add(String delta) {
        long value = number(delta, Long.MIN_VALUE);
        if (value < -MAX_ADD || value > MAX_ADD)
            throw new IllegalArgumentException("set_var add must be a whole number from -" + MAX_ADD + " to " + MAX_ADD + ", got '" + delta + "'");
        return value;
    }

    static long number(String text, long fallback) {
        if (text == null) return fallback;
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException notNumber) {
            return fallback;
        }
    }

    @Override public String toString() { return String.valueOf(values); }
}
