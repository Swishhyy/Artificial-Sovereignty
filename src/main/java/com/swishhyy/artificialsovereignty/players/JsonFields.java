package com.swishhyy.artificialsovereignty.players;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Strict readers for untrusted King JSON used by player and diplomacy fields; every failure names the field. */
public final class JsonFields {
    public static final int MAX_ITEM_KINDS = 4;
    public static final int MAX_ITEM_COUNT = 256;

    private JsonFields() {}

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

    public static String text(JsonElement element, String field, int maxLength) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException(field + " must be a string");
        String value = element.getAsString().strip();
        if (value.isEmpty() || value.length() > maxLength) throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        return value;
    }

    public static String matching(JsonElement element, String field, String pattern) {
        String value = text(element, field, 128);
        if (!value.matches(pattern)) throw new IllegalArgumentException(field + " must match " + pattern + ", got " + value);
        return value;
    }

    public static int integer(JsonElement element, String field, int minimum, int maximum) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(field + " must be a whole number");
        double value = element.getAsDouble();
        if (value != Math.rint(value) || value < minimum || value > maximum)
            throw new IllegalArgumentException(field + " must be a whole number " + minimum + "-" + maximum);
        return (int) value;
    }

    public static List<String> strings(JsonElement element, String field, int maxSize, String pattern) {
        List<String> values = new ArrayList<>();
        for (JsonElement entry : array(element, field, maxSize)) {
            String value = matching(entry, field, pattern);
            if (values.contains(value)) throw new IllegalArgumentException(field + " lists " + value + " twice");
            values.add(value);
        }
        return values;
    }

    /** 1-4 item IDs with counts 1-256, canonicalised to namespaced IDs. */
    public static Map<String, Integer> items(JsonElement element, String field) {
        JsonObject object = object(element, field);
        if (object.isEmpty() || object.size() > MAX_ITEM_KINDS)
            throw new IllegalArgumentException(field + " needs 1-" + MAX_ITEM_KINDS + " item IDs with counts");
        Map<String, Integer> items = new LinkedHashMap<>();
        for (var entry : object.entrySet()) {
            String item = Exchange.canonicalItem(entry.getKey());
            if (items.put(item, integer(entry.getValue(), field + " " + item, 1, MAX_ITEM_COUNT)) != null)
                throw new IllegalArgumentException(field + " lists " + item + " twice");
        }
        return items;
    }
}
