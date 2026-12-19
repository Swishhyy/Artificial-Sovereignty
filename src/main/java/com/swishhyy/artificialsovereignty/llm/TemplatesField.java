package com.swishhyy.artificialsovereignty.llm;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.behavior.TemplateHistory;
import java.util.HashSet;
import java.util.Set;

/** "templates": roll back to a kept version or retire templates. Also carries the behavior engine reference. */
public final class TemplatesField implements DecisionField {
    public static final String NAME = "templates";
    public static final int MAX_CHANGES = 16;
    private static final String ID = "[a-zA-Z0-9_-]{1,64}";
    private static final Set<String> FIELDS = Set.of("rollback", "retire");

    @Override public String name() { return NAME; }

    @Override public String reference() {
        return "{\"rollback\":{\"id\":2},\"retire\":[\"id\"]}. The last " + TemplateHistory.KEPT_VERSIONS + " versions of each template are kept;\n"
            + "  rollback republishes one as a new revision. Retire deletes a template and its history; its workers idle.\n"
            + "  Optional behavior fields (times in game ticks; omit to disable): per state timeoutTicks 20-2400 with onTimeout\n"
            + "  (default onFailure), maxRetries 1-10 (repeat the state before onFailure), cooldownTicks 20-24000 (wait before\n"
            + "  re-entering), transitions [{\"when\":{check_condition args},\"to\":\"state\"}] checked in order on success, else onSuccess.\n"
            + "  Behavior-level: interrupts [{\"when\":{...},\"to\":\"state\"}] (max 8, list order is priority; a holding one whose target is running blocks lower ones) checked every\n"
            + "  interruptEveryTicks 20-2400 (default 100); parameters {\"name\":\"default\"} used as ${name} in arguments.\n"
            + "  Condition {\"condition\":\"var\",\"name\":\"n\",\"equals\":\"x\"} or at_least tests set_var variables.\n"
            + "  A cycle of instant failures runs once per tick and stops the worker after 6000 ticks; add a wait or cooldownTicks.";
    }

    @Override public void validate(JsonElement value) {
        if (!value.isJsonObject()) throw new IllegalArgumentException("templates must be {\"rollback\":{...},\"retire\":[...]}");
        JsonObject templates = value.getAsJsonObject();
        for (String key : templates.keySet())
            if (!FIELDS.contains(key)) throw new IllegalArgumentException("templates has unknown field '" + key + "'; allowed: " + FIELDS);
        Set<String> rolledBack = new HashSet<>();
        if (templates.has("rollback")) {
            if (!templates.get("rollback").isJsonObject()) throw new IllegalArgumentException("templates.rollback must map template ID to version number");
            JsonObject rollback = templates.getAsJsonObject("rollback");
            if (rollback.size() > MAX_CHANGES) throw new IllegalArgumentException("templates.rollback allows at most " + MAX_CHANGES + " entries");
            for (var entry : rollback.entrySet()) {
                requireId("templates.rollback key", entry.getKey());
                JsonElement version = entry.getValue();
                if (!version.isJsonPrimitive() || !version.getAsJsonPrimitive().isNumber()
                        || version.getAsDouble() != Math.floor(version.getAsDouble()) || version.getAsDouble() < 1 || version.getAsDouble() > Integer.MAX_VALUE)
                    throw new IllegalArgumentException("templates.rollback['" + entry.getKey() + "'] must be a positive version number");
                rolledBack.add(entry.getKey());
            }
        }
        if (templates.has("retire")) {
            if (!templates.get("retire").isJsonArray()) throw new IllegalArgumentException("templates.retire must be an array of template IDs");
            var retire = templates.getAsJsonArray("retire");
            if (retire.size() > MAX_CHANGES) throw new IllegalArgumentException("templates.retire allows at most " + MAX_CHANGES + " entries");
            for (JsonElement id : retire) {
                if (!id.isJsonPrimitive() || !id.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("templates.retire entries must be template IDs");
                requireId("templates.retire entry", id.getAsString());
                if (rolledBack.contains(id.getAsString()))
                    throw new IllegalArgumentException("Template " + id.getAsString() + " cannot be both rolled back and retired");
            }
        }
    }

    private static void requireId(String where, String id) {
        if (!id.matches(ID)) throw new IllegalArgumentException(where + " '" + id + "' must match " + ID);
    }
}
