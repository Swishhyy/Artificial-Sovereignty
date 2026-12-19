package com.swishhyy.artificialsovereignty.llm;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.behavior.TemplateHistory;
import java.util.HashSet;
import java.util.Set;

/**
 * "templates": roll back, retire, copy, share, adopt and compare templates. Also carries the behavior engine
 * reference. Validation is structural; existence checks happen in the world-side handler.
 */
public final class TemplatesField implements DecisionField {
    public static final String NAME = "templates";
    public static final int MAX_CHANGES = 16;
    public static final int MAX_SHARED = 8;
    public static final int MAX_COMPARED = 4;
    private static final String ID = "[a-zA-Z0-9_-]{1,64}";
    private static final String KING = "[a-zA-Z0-9_-]{1,32}";
    /** A kept version is named id@version, e.g. farmer@2. */
    private static final String VERSIONED = ID + "(@[0-9]{1,9})?";
    private static final Set<String> FIELDS = Set.of("rollback", "retire", "copy", "share", "adopt", "compare");

    @Override public String name() { return NAME; }

    @Override public String reference() {
        return "{\"rollback\":{\"id\":2},\"retire\":[\"id\"],\"copy\":{\"new_id\":\"source_id\"},\"share\":{\"king\":\"king_2\",\"templates\":[\"id\"]},\n"
            + "  \"adopt\":{\"king_2:id\":\"local_id\"},\"compare\":[\"id\",\"id@2\"]}. The last " + TemplateHistory.KEPT_VERSIONS + " versions of each template are kept;\n"
            + "  rollback republishes one as a new revision. Retire deletes a template and its history; its workers idle.\n"
            + "  copy publishes a duplicate under a new id. share sends designs to another King (messenger mode: Kings side by side),\n"
            + "  who may adopt them. compare puts each template's (or kept version's) work totals into your knowledge notes.\n"
            + "  A behavior may set \"extends\":\"parent_id\": it inherits the parent's states, parameters and interrupts and overrides\n"
            + "  or adds its own (initialState and other options default to the parent's). The merged graph is what is published.\n"
            + "  Optional behavior fields (times in game ticks; omit to disable): per state timeoutTicks 20-2400 with onTimeout\n"
            + "  (default onFailure), maxRetries 1-10 (repeat the state before onFailure), cooldownTicks 20-24000 (wait before\n"
            + "  re-entering), transitions [{\"when\":{check_condition args},\"to\":\"state\"}] checked in order on success, else onSuccess.\n"
            + "  Behavior-level: interrupts [{\"when\":{...},\"to\":\"state\"}] (max 8, list order is priority; a holding one whose target is running blocks lower ones) checked every\n"
            + "  interruptEveryTicks 20-2400 (default 100); parameters {\"name\":\"default\"} used as ${name} in arguments.\n"
            + "  ${dept.name} and ${kingdom.name} read shared variables (set_var scope=department/kingdom); ${task.id}, ${task.description}\n"
            + "  and ${task.<arg>} read the claimed task. Condition {\"condition\":\"var\",\"name\":\"n\",\"equals\":\"x\"} or at_least tests\n"
            + "  variables (add \"scope\":\"department\" or \"kingdom\" for shared ones).\n"
            + "  A cycle of instant failures runs once per tick and stops the worker after 6000 ticks; add a wait or cooldownTicks.";
    }

    @Override public void validate(JsonElement value) {
        if (!value.isJsonObject())
            throw new IllegalArgumentException("templates must be a JSON object; e.g. {\"rollback\":{\"farmer\":2},\"retire\":[\"old_farmer\"]}");
        JsonObject templates = value.getAsJsonObject();
        for (String key : templates.keySet())
            if (!FIELDS.contains(key))
                throw new IllegalArgumentException("templates has unknown field '" + key + "'; allowed: " + FIELDS + "; e.g. {\"copy\":{\"farmer_b\":\"farmer\"}}");
        Set<String> rolledBack = new HashSet<>();
        if (templates.has("rollback")) {
            JsonObject rollback = object(templates, "rollback", "{\"farmer\":2}");
            for (var entry : rollback.entrySet()) {
                requireId("templates.rollback key", entry.getKey());
                JsonElement version = entry.getValue();
                if (!version.isJsonPrimitive() || !version.getAsJsonPrimitive().isNumber()
                        || version.getAsDouble() != Math.floor(version.getAsDouble()) || version.getAsDouble() < 1 || version.getAsDouble() > Integer.MAX_VALUE)
                    throw new IllegalArgumentException("templates.rollback['" + entry.getKey() + "'] must be a positive whole version number, got "
                        + version + "; e.g. {\"" + entry.getKey() + "\":2}");
                rolledBack.add(entry.getKey());
            }
        }
        if (templates.has("retire")) {
            var retire = array(templates, "retire", MAX_CHANGES, "[\"old_farmer\"]");
            for (JsonElement id : retire) {
                requireId("templates.retire entry", text(id, "templates.retire entry", "\"old_farmer\""));
                if (rolledBack.contains(id.getAsString()))
                    throw new IllegalArgumentException("templates: " + id.getAsString() + " cannot be both rolled back and retired in one decision; drop one");
            }
        }
        if (templates.has("copy"))
            for (var entry : object(templates, "copy", "{\"farmer_b\":\"farmer\"}").entrySet()) {
                requireId("templates.copy new id", entry.getKey());
                requireId("templates.copy source", text(entry.getValue(), "templates.copy['" + entry.getKey() + "']", "\"farmer\""));
                if (entry.getKey().equals(entry.getValue().getAsString()))
                    throw new IllegalArgumentException("templates.copy: new id and source are both '" + entry.getKey() + "'; e.g. {\"farmer_b\":\"farmer\"}");
            }
        if (templates.has("share")) {
            String example = "{\"king\":\"king_2\",\"templates\":[\"farmer\"]}";
            JsonObject share = object(templates, "share", example);
            for (String key : share.keySet())
                if (!key.equals("king") && !key.equals("templates"))
                    throw new IllegalArgumentException("templates.share has unknown field '" + key + "'; e.g. " + example);
            String king = text(share.get("king"), "templates.share king", "\"king_2\"");
            if (!king.matches(KING)) throw new IllegalArgumentException("templates.share king '" + king + "' must be a King id; e.g. " + example);
            var shared = array(share, "templates", MAX_SHARED, "[\"farmer\"]");
            if (shared.isEmpty()) throw new IllegalArgumentException("templates.share templates must list at least one template; e.g. " + example);
            for (JsonElement id : shared) requireId("templates.share templates entry", text(id, "templates.share templates entry", "\"farmer\""));
        }
        if (templates.has("adopt"))
            for (var entry : object(templates, "adopt", "{\"king_2:farmer\":\"farmer_from_king_2\"}").entrySet()) {
                if (!entry.getKey().matches(KING + ":" + ID))
                    throw new IllegalArgumentException("templates.adopt key '" + entry.getKey() + "' must be king:template as listed in your observation; e.g. {\"king_2:farmer\":\"farmer2\"}");
                requireId("templates.adopt local id", text(entry.getValue(), "templates.adopt['" + entry.getKey() + "']", "\"farmer2\""));
            }
        if (templates.has("compare")) {
            var compare = array(templates, "compare", MAX_COMPARED, "[\"farmer\",\"farmer@2\"]");
            for (JsonElement id : compare) {
                String name = text(id, "templates.compare entry", "\"farmer@2\"");
                if (!name.matches(VERSIONED))
                    throw new IllegalArgumentException("templates.compare entry '" + name + "' must be a template id or id@version; e.g. [\"farmer\",\"farmer@2\"]");
            }
        }
    }

    private static JsonObject object(JsonObject parent, String key, String example) {
        JsonElement value = parent.get(key);
        if (!value.isJsonObject()) throw new IllegalArgumentException("templates." + key + " must be a JSON object; e.g. {\"" + key + "\":" + example + "}");
        if (value.getAsJsonObject().size() > MAX_CHANGES)
            throw new IllegalArgumentException("templates." + key + " allows at most " + MAX_CHANGES + " entries; e.g. {\"" + key + "\":" + example + "}");
        return value.getAsJsonObject();
    }

    private static com.google.gson.JsonArray array(JsonObject parent, String key, int max, String example) {
        JsonElement value = parent.get(key);
        if (value == null || !value.isJsonArray())
            throw new IllegalArgumentException("templates." + key + " must be a JSON array; e.g. \"" + key + "\":" + example);
        if (value.getAsJsonArray().size() > max)
            throw new IllegalArgumentException("templates." + key + " allows at most " + max + " entries; e.g. \"" + key + "\":" + example);
        return value.getAsJsonArray();
    }

    private static String text(JsonElement value, String where, String example) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException(where + " must be a JSON string; e.g. " + example);
        return value.getAsString();
    }

    private static void requireId(String where, String id) {
        if (!id.matches(ID))
            throw new IllegalArgumentException(where + " '" + id + "' must be 1-64 letters, digits, '_' or '-'; e.g. \"farmer_v2\"");
    }
}
