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

    @Override public String name() { return NAME; }

    @Override public String reference() {
        return "{\"citizen UUID\":{\"template\":\"id\",\"args\":{\"parameter\":\"value\"}}} assigns a template with values\n"
            + "  for its declared parameters (others keep defaults). The template must already exist from an earlier decision.";
    }

    @Override public void validate(JsonElement value) {
        if (!value.isJsonObject()) throw new IllegalArgumentException("assign must be an object keyed by citizen UUID");
        JsonObject assign = value.getAsJsonObject();
        if (assign.size() > MAX_ENTRIES) throw new IllegalArgumentException("assign allows at most " + MAX_ENTRIES + " citizens");
        for (var entry : assign.entrySet()) {
            String where = "assign['" + entry.getKey() + "']";
            if (entry.getKey().isBlank() || entry.getKey().length() > 64) throw new IllegalArgumentException(where + ": key must be a citizen UUID");
            if (!entry.getValue().isJsonObject()) throw new IllegalArgumentException(where + " must be {\"template\":\"id\",\"args\":{...}}");
            JsonObject target = entry.getValue().getAsJsonObject();
            for (String key : target.keySet())
                if (!ENTRY_FIELDS.contains(key)) throw new IllegalArgumentException(where + " has unknown field '" + key + "'; allowed: " + ENTRY_FIELDS);
            JsonElement template = target.get("template");
            if (template == null || !template.isJsonPrimitive() || !template.getAsJsonPrimitive().isString()
                    || !template.getAsString().matches("[a-zA-Z0-9_-]{1,64}"))
                throw new IllegalArgumentException(where + " field 'template' must be a template ID");
            if (!target.has("args")) continue;
            if (!target.get("args").isJsonObject()) throw new IllegalArgumentException(where + " field 'args' must be an object of text values");
            JsonObject args = target.getAsJsonObject("args");
            if (args.size() > BehaviorMachine.MAX_PARAMETERS)
                throw new IllegalArgumentException(where + " field 'args' allows at most " + BehaviorMachine.MAX_PARAMETERS + " entries");
            for (var arg : args.entrySet())
                if (!arg.getValue().isJsonPrimitive() || !arg.getValue().getAsJsonPrimitive().isString()
                        || arg.getValue().getAsString().length() > BehaviorMachine.MAX_PARAMETER_LENGTH)
                    throw new IllegalArgumentException(where + " args '" + arg.getKey() + "' must be text of at most "
                        + BehaviorMachine.MAX_PARAMETER_LENGTH + " characters");
        }
    }
}
