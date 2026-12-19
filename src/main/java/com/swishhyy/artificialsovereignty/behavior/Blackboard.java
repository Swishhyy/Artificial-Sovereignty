package com.swishhyy.artificialsovereignty.behavior;

import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded per-worker variables written by set_var and read through ${name} or condition=var. */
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
        String name = arguments.get("name");
        if (name == null || !name.matches(NAME)) throw new IllegalArgumentException("set_var name must match " + NAME);
        boolean hasValue = arguments.containsKey("value");
        if (hasValue == arguments.containsKey("add")) throw new IllegalArgumentException("set_var needs exactly one of value or add");
        set(name, hasValue ? arguments.get("value") : Long.toString(number(get(name), 0) + add(arguments.get("add"))));
    }

    private void set(String name, String value) {
        if (value == null || value.length() > MAX_VALUE_LENGTH)
            throw new IllegalArgumentException("set_var value must be at most " + MAX_VALUE_LENGTH + " characters");
        if (values == null) values = new LinkedHashMap<>();
        if (!values.containsKey(name) && values.size() >= MAX_VARIABLES)
            throw new IllegalArgumentException("A worker holds at most " + MAX_VARIABLES + " variables");
        values.put(name, value);
    }

    private static long add(String delta) {
        long value = number(delta, Long.MIN_VALUE);
        if (value < -MAX_ADD || value > MAX_ADD) throw new IllegalArgumentException("set_var add must be an integer from -" + MAX_ADD + " to " + MAX_ADD);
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
