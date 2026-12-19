package com.swishhyy.artificialsovereignty.llm;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import java.util.Set;

/** "assign": per-citizen template assignment with parameter values. */
public final class AssignField implements DecisionField {
    public static final String NAME = "assign";
    public static final int MAX_ENTRIES = 128;
    private static final Set<String> ENTRY_FIELDS = Set.of("template", "args");
    private static final String EXAMPLE = "{\"<citizen uuid>\":{\"template\":\"farm\",\"args\":{\"crop\":\"wheat\"}}}";

    @Override public String name() { return NAME; }

    @Override public String reference() {
        return "{\"citizen UUID\":{\"template\":\"id\",\"args\":{\"parameter\":\"value\"}}} assigns a template with values\n"
            + "  for its declared parameters (others keep defaults). The template must already exist from an earlier decision.";
    }

    @Override public void validate(JsonElement value) {
        if (!value.isJsonObject()) throw new IllegalArgumentException("Field 'assign' must be a JSON object keyed by citizen UUID; e.g. " + EXAMPLE);
        JsonObject assign = value.getAsJsonObject();
        if (assign.size() > MAX_ENTRIES) throw new IllegalArgumentException("Field 'assign' allows at most " + MAX_ENTRIES + " citizens, got " + assign.size() + "; split it across reviews");
        for (var entry : assign.entrySet()) {
            String where = "assign['" + entry.getKey() + "']";
            if (entry.getKey().isBlank() || entry.getKey().length() > 64) throw new IllegalArgumentException(where + ": key must be a citizen UUID of at most 64 characters; e.g. " + EXAMPLE);
            if (!entry.getValue().isJsonObject()) throw new IllegalArgumentException(where + " must be an object like {\"template\":\"farm\",\"args\":{\"crop\":\"wheat\"}}, got " + entry.getValue());
            JsonObject target = entry.getValue().getAsJsonObject();
            for (String key : target.keySet())
                if (!ENTRY_FIELDS.contains(key)) throw new IllegalArgumentException(where + " has unknown field '" + key + "'; allowed: " + ENTRY_FIELDS + ", e.g. " + EXAMPLE);
            JsonElement template = target.get("template");
            if (template == null || !template.isJsonPrimitive() || !template.getAsJsonPrimitive().isString()
                    || !template.getAsString().matches("[a-zA-Z0-9_-]{1,64}"))
                throw new IllegalArgumentException(where + " field 'template' must be an existing template ID (1-64 letters, digits, '_' or '-'), got " + template + "; e.g. \"template\":\"farm\"");
            if (!target.has("args")) continue;
            if (!target.get("args").isJsonObject()) throw new IllegalArgumentException(where + " field 'args' must be an object of text values; e.g. \"args\":{\"crop\":\"wheat\"}");
            JsonObject args = target.getAsJsonObject("args");
            if (args.size() > BehaviorMachine.MAX_PARAMETERS)
                throw new IllegalArgumentException(where + " field 'args' allows at most " + BehaviorMachine.MAX_PARAMETERS + " entries, got " + args.size() + "; drop the ones that match defaults");
            for (var arg : args.entrySet())
                if (!arg.getValue().isJsonPrimitive() || !arg.getValue().getAsJsonPrimitive().isString()
                        || arg.getValue().getAsString().length() > BehaviorMachine.MAX_PARAMETER_LENGTH)
                    throw new IllegalArgumentException(where + " args '" + arg.getKey() + "' must be text of at most "
                        + BehaviorMachine.MAX_PARAMETER_LENGTH + " characters; e.g. \"" + arg.getKey() + "\":\"wheat\" (numbers too go in quotes)");
        }
    }
}
