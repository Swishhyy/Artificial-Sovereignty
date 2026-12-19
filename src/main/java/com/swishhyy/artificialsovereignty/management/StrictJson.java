package com.swishhyy.artificialsovereignty.management;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Strict readers for untrusted King JSON; every failure names the offending field. */
final class StrictJson {
    static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,32}");
    static final Pattern TEMPLATE = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    static final Pattern ITEM = Pattern.compile("([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}");

    private StrictJson() {}

    static JsonObject object(JsonElement element, String field) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException(field + " must be an object");
        return element.getAsJsonObject();
    }

    static JsonArray array(JsonElement element, String field, int maxSize) {
        if (element == null || !element.isJsonArray()) throw new IllegalArgumentException(field + " must be an array");
        if (element.getAsJsonArray().size() > maxSize) throw new IllegalArgumentException(field + " allows at most " + maxSize + " entries");
        return element.getAsJsonArray();
    }

    static void onlyKeys(JsonObject object, Set<String> allowed, String field) {
        for (String key : object.keySet())
            if (!allowed.contains(key)) throw new IllegalArgumentException(field + " has unknown key " + key + "; allowed " + allowed);
    }

    static String text(JsonElement element, String field, int maxLength) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException(field + " must be a string");
        String value = element.getAsString().strip();
        if (value.isEmpty() || value.length() > maxLength) throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        return value;
    }

    static String matching(JsonElement element, String field, Pattern pattern) {
        String value = text(element, field, 128);
        if (!pattern.matcher(value).matches()) throw new IllegalArgumentException(field + " has invalid format: " + value);
        return value;
    }

    static int integer(JsonElement element, String field, int minimum, int maximum) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(field + " must be a whole number");
        double value = element.getAsDouble();
        if (value != Math.rint(value) || value < minimum || value > maximum)
            throw new IllegalArgumentException(field + " must be a whole number " + minimum + "-" + maximum);
        return (int) value;
    }

    static List<String> distinctList(JsonElement element, String field, int maxSize, Pattern pattern) {
        List<String> values = new ArrayList<>();
        for (JsonElement entry : array(element, field, maxSize)) {
            String value = matching(entry, field, pattern);
            if (values.contains(value)) throw new IllegalArgumentException(field + " lists " + value + " twice");
            values.add(value);
        }
        return values;
    }

    static Map<String, String> stringMap(JsonElement element, String field, int maxEntries, int maxValue) {
        JsonObject object = object(element, field);
        if (object.size() > maxEntries) throw new IllegalArgumentException(field + " allows at most " + maxEntries + " entries");
        Map<String, String> values = new LinkedHashMap<>();
        for (var entry : object.entrySet()) {
            if (!ID.matcher(entry.getKey()).matches()) throw new IllegalArgumentException(field + " key has invalid format: " + entry.getKey());
            values.put(entry.getKey(), text(entry.getValue(), field + "." + entry.getKey(), maxValue));
        }
        return values;
    }
}
