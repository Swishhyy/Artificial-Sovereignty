package com.swishhyy.artificialsovereignty.memory;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** A validated "recall" request: plain-text terms (never a pattern) plus optional category and day filters. */
public record RecallQuery(List<String> terms, String category, Long fromDay, Long toDay, int limit) {
    public static final int MAX_QUERY = 100;
    public static final int MAX_LIMIT = 20;
    public static final int DEFAULT_LIMIT = 10;
    private static final long MAX_DAY = 100_000_000L;
    private static final String CATEGORY_PATTERN = "[a-z0-9_]{1,40}";
    private static final Set<String> KEYS = Set.of("query", "category", "fromDay", "toDay", "limit");

    public static RecallQuery parse(JsonElement value) {
        if (value == null || !value.isJsonObject())
            throw new IllegalArgumentException("recall must be an object {\"query\":\"text\",...}");
        JsonObject fields = value.getAsJsonObject();
        for (String key : fields.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("recall: unknown key " + key + "; allowed: " + KEYS);
        JsonPrimitive query = string(fields, "query");
        if (query == null) throw new IllegalArgumentException("recall.query is required (text, may be \"\")");
        if (query.getAsString().length() > MAX_QUERY)
            throw new IllegalArgumentException("recall.query must be at most " + MAX_QUERY + " characters");
        JsonPrimitive category = string(fields, "category");
        if (category != null && !category.getAsString().matches(CATEGORY_PATTERN))
            throw new IllegalArgumentException("recall.category must match " + CATEGORY_PATTERN);
        Long fromDay = whole(fields, "fromDay", 0, MAX_DAY);
        Long toDay = whole(fields, "toDay", 0, MAX_DAY);
        if (fromDay != null && toDay != null && fromDay > toDay)
            throw new IllegalArgumentException("recall.fromDay must not be after toDay");
        Long limit = whole(fields, "limit", 1, MAX_LIMIT);
        List<String> terms = Arrays.stream(query.getAsString().toLowerCase(Locale.ROOT).split("\\s+"))
            .filter(term -> !term.isEmpty()).toList();
        return new RecallQuery(terms, category == null ? null : category.getAsString(), fromDay, toDay,
            limit == null ? DEFAULT_LIMIT : limit.intValue());
    }

    public boolean matches(MemoryEvent event) {
        if (category != null && !category.equals(event.category())) return false;
        if (fromDay != null || toDay != null) {
            if (event.day() == MemoryEvent.UNKNOWN_DAY) return false;
            if (fromDay != null && event.day() < fromDay) return false;
            if (toDay != null && event.day() > toDay) return false;
        }
        String text = (event.category() + " " + event.summary()).toLowerCase(Locale.ROOT);
        return terms.stream().allMatch(text::contains);
    }

    @Override public String toString() {
        return "\"" + String.join(" ", terms) + "\"" + (category == null ? "" : " category=" + category)
            + (fromDay == null ? "" : " fromDay=" + fromDay) + (toDay == null ? "" : " toDay=" + toDay);
    }

    private static JsonPrimitive string(JsonObject fields, String key) {
        if (!fields.has(key)) return null;
        JsonElement element = fields.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("recall." + key + " must be text");
        return element.getAsJsonPrimitive();
    }

    private static Long whole(JsonObject fields, String key, long min, long max) {
        if (!fields.has(key)) return null;
        JsonElement element = fields.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("recall." + key + " must be a whole number");
        double number = element.getAsDouble();
        if (number != Math.rint(number) || number < min || number > max)
            throw new IllegalArgumentException("recall." + key + " must be a whole number from " + min + " to " + max);
        return (long) number;
    }
}
