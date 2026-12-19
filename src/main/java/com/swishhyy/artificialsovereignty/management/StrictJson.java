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

/**
 * Strict readers for untrusted King JSON. Every failure names the offending field and the rule it broke,
 * and ends with a corrected example the model can copy.
 */
final class StrictJson {
    static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,32}");
    static final Pattern TEMPLATE = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    static final Pattern ITEM = Pattern.compile("([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}");
    static final String UUID_EXAMPLE = "\"1a2b3c4d-0000-4000-8000-00000000abcd\"";

    private StrictJson() {}

    static IllegalArgumentException invalid(String field, String rule, String example) {
        return new IllegalArgumentException(field + " " + rule + "; e.g. " + example);
    }

    static JsonObject object(JsonElement element, String field, String example) {
        if (element == null || !element.isJsonObject()) throw invalid(field, "must be a JSON object", example);
        return element.getAsJsonObject();
    }

    static JsonArray array(JsonElement element, String field, int maxSize, String example) {
        if (element == null || !element.isJsonArray()) throw invalid(field, "must be a JSON array", example);
        if (element.getAsJsonArray().size() > maxSize)
            throw invalid(field, "allows at most " + maxSize + " entries, got " + element.getAsJsonArray().size(), example);
        return element.getAsJsonArray();
    }

    static void onlyKeys(JsonObject object, Set<String> allowed, String field) {
        for (String key : object.keySet())
            if (!allowed.contains(key))
                throw new IllegalArgumentException(field + " has unknown key '" + key + "'; allowed keys: " + new java.util.TreeSet<>(allowed));
    }

    static String text(JsonElement element, String field, int maxLength, String example) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw invalid(field, "must be a JSON string", example);
        String value = element.getAsString().strip();
        if (value.isEmpty() || value.length() > maxLength)
            throw invalid(field, "must be 1-" + maxLength + " characters, got " + value.length(), example);
        return value;
    }

    static String matching(JsonElement element, String field, Pattern pattern, String example) {
        String value = text(element, field, 128, example);
        if (!pattern.matcher(value).matches()) throw invalid(field, "'" + value + "' must match " + pattern.pattern(), example);
        return value;
    }

    static boolean bool(JsonElement element, String field, String example) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean())
            throw invalid(field, "must be true or false", example);
        return element.getAsBoolean();
    }

    static int integer(JsonElement element, String field, int minimum, int maximum) {
        String example = field.substring(field.lastIndexOf(' ') + 1) + "\":" + minimum;
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
            throw invalid(field, "must be a JSON number " + minimum + "-" + maximum + ", not text", "\"" + example);
        double value = element.getAsDouble();
        if (value != Math.rint(value) || value < minimum || value > maximum)
            throw invalid(field, "must be a whole number " + minimum + "-" + maximum + ", got " + element, "\"" + example);
        return (int) value;
    }

    static List<String> distinctList(JsonElement element, String field, int maxSize, Pattern pattern, String example) {
        List<String> values = new ArrayList<>();
        for (JsonElement entry : array(element, field, maxSize, "[" + example + "]")) {
            String value = matching(entry, field, pattern, example);
            if (values.contains(value)) throw invalid(field, "lists " + value + " twice", "[" + example + "]");
            values.add(value);
        }
        return values;
    }

    static Map<String, String> stringMap(JsonElement element, String field, int maxEntries, int maxValue) {
        String example = "{\"key\":\"text\"}";
        JsonObject object = object(element, field, example);
        if (object.size() > maxEntries) throw invalid(field, "allows at most " + maxEntries + " entries", example);
        Map<String, String> values = new LinkedHashMap<>();
        for (var entry : object.entrySet()) {
            if (!ID.matcher(entry.getKey()).matches())
                throw invalid(field, "key '" + entry.getKey() + "' must match " + ID.pattern(), example);
            values.put(entry.getKey(), text(entry.getValue(), field + "." + entry.getKey(), maxValue, "\"text\""));
        }
        return values;
    }

    /** Item ID to whole-number count, with item IDs normalised to the minecraft namespace. */
    static Map<String, Integer> itemCounts(JsonElement element, String field, int maxEntries, int maxCount) {
        String example = "{\"bread\":8,\"oak_log\":16}";
        JsonObject json = object(element, field, example);
        if (json.size() > maxEntries) throw invalid(field, "allows at most " + maxEntries + " items, got " + json.size(), example);
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (var entry : json.entrySet()) {
            if (!ITEM.matcher(entry.getKey()).matches()) throw invalid(field, "has invalid item ID '" + entry.getKey() + "'", example);
            String item = entry.getKey().contains(":") ? entry.getKey() : "minecraft:" + entry.getKey();
            counts.merge(item, integer(entry.getValue(), field + "." + entry.getKey(), 1, maxCount), Integer::sum);
        }
        return counts;
    }
}
