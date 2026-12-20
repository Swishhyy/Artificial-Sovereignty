package com.swishhyy.artificialsovereignty.llm;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Parses a provider's model listing (Ollama /api/tags, OpenAI-style /models, Anthropic /v1/models,
 * Gemini /v1beta/models) into a bounded, sorted list of safe model IDs. Untrusted input: entries that
 * do not look like model IDs are dropped rather than shown.
 */
public final class ModelList {
    public static final int MAX_MODELS = 200;
    private static final Pattern MODEL_ID = Pattern.compile("[A-Za-z0-9._:/@+-]{1,128}");
    private static final String GEMINI_PREFIX = "models/";

    private ModelList() {}

    /** Path appended to the administrator-configured endpoint for a provider's listing. */
    public static String path(String provider) {
        return switch (provider) {
            case "ollama" -> "/api/tags";
            case "openai", "openai_compatible" -> "/models";
            case "anthropic" -> "/v1/models?limit=" + Math.min(MAX_MODELS, 1000);
            case "gemini" -> "/v1beta/models?pageSize=" + MAX_MODELS;
            default -> throw new IllegalArgumentException("Provider " + provider + " has no model listing; set the model by hand");
        };
    }

    public static List<String> parse(String provider, String body) {
        JsonObject root;
        try {
            root = JsonParser.parseString(body).getAsJsonObject();
        } catch (RuntimeException malformed) {
            throw new IllegalArgumentException("Model listing is not a JSON object", malformed);
        }
        TreeSet<String> models = new TreeSet<>();
        switch (provider) {
            case "ollama" -> collect(root.getAsJsonArray("models"), "name", models);
            case "gemini" -> {
                JsonArray entries = root.getAsJsonArray("models");
                if (entries != null) for (JsonElement entry : entries) {
                    if (!entry.isJsonObject() || !generatesContent(entry.getAsJsonObject())) continue;
                    String name = text(entry.getAsJsonObject(), "name");
                    if (name != null) add(name.startsWith(GEMINI_PREFIX) ? name.substring(GEMINI_PREFIX.length()) : name, models);
                }
            }
            default -> collect(root.getAsJsonArray("data"), "id", models);
        }
        return List.copyOf(models);
    }

    private static boolean generatesContent(JsonObject model) {
        JsonElement methods = model.get("supportedGenerationMethods");
        if (methods == null || !methods.isJsonArray()) return true;
        for (JsonElement method : methods.getAsJsonArray())
            if (method.isJsonPrimitive() && "generateContent".equals(method.getAsString())) return true;
        return false;
    }

    private static void collect(JsonArray entries, String key, TreeSet<String> models) {
        if (entries == null) return;
        for (JsonElement entry : entries) if (entry.isJsonObject()) {
            String id = text(entry.getAsJsonObject(), key);
            if (id != null) add(id, models);
        }
    }

    private static void add(String id, TreeSet<String> models) {
        if (models.size() < MAX_MODELS && MODEL_ID.matcher(id).matches()) models.add(id);
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }
}
