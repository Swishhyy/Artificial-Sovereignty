package com.swishhyy.artificialsovereignty.llm;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.ArgumentRule;
import com.swishhyy.artificialsovereignty.behavior.ConditionCatalog;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveArguments;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.economy.SurvivalRecipes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The King's capability reference in two sizes: a compact index for the system prompt (every
 * primitive, condition and decision field by name with a short summary) and the full text served on
 * demand through knowledge queries ("primitive:NAME", "field:NAME", "condition:NAME"). Summaries are
 * derived from the full texts, so a newly registered primitive or field appears in both without
 * extra work. Minecraft-free.
 */
public final class KingReference {
    public static final String PRIMITIVE_QUERY = "primitive:";
    public static final String FIELD_QUERY = "field:";
    public static final String CONDITION_QUERY = "condition:";
    /** Longest primitive summary in the index; the full text is one query away. */
    static final int SUMMARY_CHARACTERS = 56;
    /** Most top-level keys listed for one decision field. */
    static final int MAX_FIELD_KEYS = 8;
    private static final String CLIPPED = "…";
    private static final String CRAFT = "craft";
    /** A sentence end, not the dot of "e.g." or "i.e.". */
    private static final Pattern SENTENCE_END = Pattern.compile("(?<!e\\.g)(?<!i\\.e)\\.\\s");

    private KingReference() {}

    /** One line per primitive: "- name: summary". */
    public static String primitiveIndex() {
        StringBuilder text = new StringBuilder();
        for (String name : PrimitiveCatalog.names())
            text.append("- ").append(name).append(": ").append(summary(PrimitiveCatalog.reference(name))).append('\n');
        return text.toString();
    }

    /** One line per optional decision field: "- "name": its top-level keys, or a short summary". */
    public static String fieldIndex() {
        StringBuilder text = new StringBuilder();
        for (DecisionField field : DecisionFields.all())
            text.append("- \"").append(field.name()).append("\": ").append(fieldSummary(field.reference())).append('\n');
        return text.toString();
    }

    /** Every condition name on one line. */
    public static String conditionIndex() {
        return String.join(", ", ConditionCatalog.names());
    }

    /**
     * The full reference for a "primitive:", "field:" or "condition:" query, or empty when the term
     * is not one of these. Unknown names are answered with a hint rather than silently ignored.
     */
    public static Optional<String> answer(String term) {
        if (term == null) return Optional.empty();
        String trimmed = term.strip();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith(PRIMITIVE_QUERY)) return Optional.of(primitive(lower.substring(PRIMITIVE_QUERY.length()).strip()));
        if (lower.startsWith(FIELD_QUERY)) return Optional.of(field(trimmed.substring(FIELD_QUERY.length()).strip()));
        if (lower.startsWith(CONDITION_QUERY)) return Optional.of(condition(lower.substring(CONDITION_QUERY.length()).strip()));
        return Optional.empty();
    }

    private static String primitive(String name) {
        String reference = PrimitiveCatalog.reference(name);
        if (reference == null) return PRIMITIVE_QUERY + name + ": unknown primitive; the primitive names are listed in your system prompt";
        StringBuilder text = new StringBuilder(PRIMITIVE_QUERY).append(name).append(": ").append(oneLine(reference));
        ArgumentRule rule = PrimitiveArguments.rule(name);
        if (rule != null) text.append(" Checked when published: ").append(rule.describe());
        if (CRAFT.equals(name)) text.append(" Basic recipes for item=: ").append(basicRecipes());
        return text.toString();
    }

    /** Names craft item= accepts without a grid. */
    public static String basicCraftItems() {
        return String.join(", ", new java.util.TreeSet<>(SurvivalRecipes.RECIPES.keySet()));
    }

    /** "bread: 3 wheat → 1 at table" for each basic recipe. */
    static String basicRecipes() {
        List<String> recipes = new ArrayList<>();
        new java.util.TreeMap<>(SurvivalRecipes.RECIPES).forEach((item, recipe) -> recipes.add(item + ": "
            + String.join(" + ", new java.util.TreeMap<>(recipe.inputs()).entrySet().stream().map(input -> input.getValue() + " " + input.getKey()).toList())
            + " → " + recipe.output() + (recipe.table() ? " at table" : "")));
        return String.join("; ", recipes);
    }

    private static String field(String name) {
        for (DecisionField field : DecisionFields.all())
            if (field.name().equalsIgnoreCase(name)) return FIELD_QUERY + field.name() + ": \"" + field.name() + "\": " + oneLine(field.reference());
        return FIELD_QUERY + name + ": unknown optional field; the base fields are shown in full in your system prompt";
    }

    private static String condition(String name) {
        ArgumentRule rule = ConditionCatalog.rule(Map.of("condition", name));
        if (rule == null) return CONDITION_QUERY + name + ": unknown condition; allowed: " + conditionIndex();
        return CONDITION_QUERY + name + ": " + rule.describe();
    }

    /** The first sentence or line, clipped at a word boundary. */
    static String summary(String reference) {
        String first = reference.strip();
        int newline = first.indexOf('\n');
        if (newline >= 0) first = first.substring(0, newline);
        Matcher sentence = SENTENCE_END.matcher(first);
        if (sentence.find()) first = first.substring(0, sentence.start() + 1);
        first = first.strip();
        if (first.length() <= SUMMARY_CHARACTERS) return first;
        int cut = first.lastIndexOf(' ', SUMMARY_CHARACTERS - CLIPPED.length());
        if (cut <= 0) cut = SUMMARY_CHARACTERS - CLIPPED.length();
        return first.substring(0, cut).replaceAll("[,;:( ]+$", "") + CLIPPED;
    }

    /**
     * A field documented by a JSON example is summarised by its shape: the top-level keys, a list of
     * objects as "list of {keys}", or a map of King-chosen names (an example entry is "" to forget, or
     * the only entry holds an object) as "name → {keys}". Anything else by its first sentence.
     */
    static String fieldSummary(String reference) {
        JsonElement example = leadingJson(reference);
        if (example == null) {
            List<String> keys = textualKeys(reference);
            return keys.isEmpty() ? summary(reference) : String.join(", ", keys.stream().limit(MAX_FIELD_KEYS).toList());
        }
        if (example.isJsonArray()) {
            JsonArray list = example.getAsJsonArray();
            return list.isEmpty() || !list.get(0).isJsonObject() ? summary(reference) : "list of {" + keys(list.get(0).getAsJsonObject()) + "}";
        }
        JsonObject object = example.getAsJsonObject();
        if (object.isEmpty()) return summary(reference);
        boolean namedMap = object.size() == 1 && object.entrySet().iterator().next().getValue().isJsonObject()
            || object.entrySet().stream().anyMatch(entry -> isEmptyText(entry.getValue()));
        if (!namedMap) return keys(object);
        JsonElement entry = object.entrySet().iterator().next().getValue();
        String value = entry.isJsonObject() ? "{" + keys(entry.getAsJsonObject()) + "}" : entry.isJsonArray() ? "[list]" : "text";
        return "name → " + value;
    }

    private static boolean isEmptyText(JsonElement value) {
        return value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && value.getAsString().isEmpty();
    }

    private static String keys(JsonObject object) {
        List<String> keys = new ArrayList<>(object.keySet());
        String shown = String.join(", ", keys.stream().limit(MAX_FIELD_KEYS).toList());
        return keys.size() > MAX_FIELD_KEYS ? shown + ", +" + (keys.size() - MAX_FIELD_KEYS) + " more" : shown;
    }

    /** The JSON object or list a reference text starts with, or null when it starts with prose or is not valid JSON. */
    static JsonElement leadingJson(String reference) {
        String text = reference.strip();
        if (!text.startsWith("{") && !text.startsWith("[")) return null;
        int depth = 0;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == '"') {
                index = closingQuote(text, index);
                if (index < 0) return null;
            } else if (character == '{' || character == '[') {
                depth++;
            } else if ((character == '}' || character == ']') && --depth == 0) {
                try {
                    return JsonParser.parseString(text.substring(0, index + 1));
                } catch (JsonParseException notJson) {
                    // A hand-written example that is not strict JSON is summarised by its prose instead.
                    return null;
                }
            }
        }
        return null;
    }

    /** Top-level keys of a leading example that is JSON-like but not strict JSON (e.g. "a"|null). */
    static List<String> textualKeys(String reference) {
        List<String> keys = new ArrayList<>();
        String text = reference.strip();
        if (!text.startsWith("{")) return keys;
        int depth = 0;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == '"') {
                int end = closingQuote(text, index);
                if (end < 0) return keys;
                if (depth == 1 && end + 1 < text.length() && text.charAt(end + 1) == ':') keys.add(text.substring(index + 1, end));
                index = end;
            } else if (character == '{' || character == '[') {
                depth++;
            } else if ((character == '}' || character == ']') && --depth == 0) {
                return keys;
            }
        }
        return keys;
    }

    private static int closingQuote(String text, int open) {
        for (int index = open + 1; index < text.length(); index++) {
            if (text.charAt(index) == '\\') index++;
            else if (text.charAt(index) == '"') return index;
        }
        return -1;
    }

    private static String oneLine(String text) {
        return text.strip().replaceAll("\\s*\\n\\s*", " ");
    }
}
