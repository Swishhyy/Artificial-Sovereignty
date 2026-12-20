package com.swishhyy.artificialsovereignty.construction;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Set;
import java.util.regex.Pattern;

/** Strict readers for untrusted King JSON in the construction and logistics fields; failures name the field. */
public final class JsonRead {
    public static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");
    public static final Pattern BLUEPRINT = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    /** Short King-chosen labels such as a building's purpose; letters, digits, spaces, _ and -. */
    public static final Pattern LABEL = Pattern.compile("[a-zA-Z0-9 _-]{1,32}");
    public static final int MAX_HORIZONTAL = 30_000_000;
    public static final int MAX_VERTICAL = 2_048;

    private JsonRead() {}

    public static JsonObject object(JsonElement element, String field) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException(field + " must be an object");
        return element.getAsJsonObject();
    }

    public static JsonArray array(JsonElement element, String field, int maxSize) {
        if (element == null || !element.isJsonArray()) throw new IllegalArgumentException(field + " must be an array");
        if (element.getAsJsonArray().size() > maxSize) throw new IllegalArgumentException(field + " allows at most " + maxSize + " entries");
        return element.getAsJsonArray();
    }

    public static void onlyKeys(JsonObject object, Set<String> allowed, String field) {
        for (String key : object.keySet())
            if (!allowed.contains(key)) throw new IllegalArgumentException(field + " has unknown key " + key + "; allowed " + allowed);
    }

    public static boolean isString(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    public static String matching(JsonElement element, String field, Pattern pattern) {
        if (!isString(element) || !pattern.matcher(element.getAsString()).matches())
            throw new IllegalArgumentException(field + " must be text matching " + pattern);
        return element.getAsString();
    }

    public static int integer(JsonElement element, String field, int minimum, int maximum) {
        if (element == null) throw new IllegalArgumentException(field + " is missing; it must be a whole number");
        double value;
        try {
            // Models often quote numbers ("488"); the text must still be a plain number.
            value = element.isJsonPrimitive() ? Double.parseDouble(element.getAsString().strip()) : Double.NaN;
        } catch (NumberFormatException notNumber) {
            value = Double.NaN;
        }
        if (Double.isNaN(value)) throw new IllegalArgumentException(field + " must be a whole number, got " + element);
        if (value != Math.rint(value) || value < minimum || value > maximum)
            throw new IllegalArgumentException(field + " must be a whole number " + minimum + " to " + maximum);
        return (int) value;
    }

    /** An optional string-to-string object (params, substitutions); numbers are read as their text. */
    public static java.util.Map<String, String> strings(JsonElement element, String field, int maxSize) {
        JsonObject object = object(element, field);
        if (object.size() > maxSize) throw new IllegalArgumentException(field + " allows at most " + maxSize + " entries");
        java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
        for (var entry : object.entrySet()) {
            JsonElement value = entry.getValue();
            if (value == null || !value.isJsonPrimitive() || value.getAsJsonPrimitive().isBoolean())
                throw new IllegalArgumentException(field + "." + entry.getKey() + " must be text or a whole number");
            values.put(entry.getKey(), value.getAsJsonPrimitive().isNumber()
                ? Integer.toString(integer(value, field + "." + entry.getKey(), 0, 999)) : value.getAsString());
        }
        return values;
    }

    /** Required integer block coordinates x, y and z of an object. */
    public static int[] position(JsonObject object, String field) {
        return new int[] {integer(object.get("x"), field + ".x", -MAX_HORIZONTAL, MAX_HORIZONTAL),
            integer(object.get("y"), field + ".y", -MAX_VERTICAL, MAX_VERTICAL),
            integer(object.get("z"), field + ".z", -MAX_HORIZONTAL, MAX_HORIZONTAL)};
    }
}
