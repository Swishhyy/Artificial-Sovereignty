package com.swishhyy.artificialsovereignty.governance;

import com.google.gson.JsonElement;

/** Strict readers for untrusted decision JSON; each failure names the offending field. */
final class DecisionJson {
    private DecisionJson() {}

    static String text(JsonElement element, int max, String field) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()
            || element.getAsString().length() > max)
            throw new IllegalArgumentException(field + " must be a string of at most " + max + " characters");
        return element.getAsString();
    }

    static long whole(JsonElement element, long min, long max, String field) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(field + " must be a whole number");
        double value = element.getAsDouble();
        if (value != Math.rint(value) || value < min || value > max)
            throw new IllegalArgumentException(field + " must be a whole number from " + min + " to " + max);
        return element.getAsLong();
    }

    /** A King id or player subject: non-blank, no whitespace, at most 64 characters. */
    static String identifier(JsonElement element, String field) {
        String value = text(element, 64, field);
        if (!value.matches("\\S{1,64}")) throw new IllegalArgumentException(field + " must be a non-blank identifier without spaces");
        return value;
    }
}
