package com.swishhyy.artificialsovereignty.management;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.Set;

/** "emergency": the King declares or ends a kingdom-wide emergency and switches the automatic trigger. */
public final class EmergencyField implements DecisionField {
    public static final String NAME = "emergency";
    static final String EXAMPLE = "{\"active\":true,\"reason\":\"raiders at the east gate\"} or {\"active\":false} or {\"auto\":true}";
    private static final Set<String> KEYS = Set.of("active", "reason", "auto");

    /** A validated emergency order; null members leave that setting unchanged. */
    public record Order(Boolean active, String reason, Boolean auto) {}

    @Override public String name() { return NAME; }

    @Override public String reference() {
        return EXAMPLE + "\n"
            + "  While active, members of departments with an emergencyTemplate run it; their previous assignments return\n"
            + "  when it ends. auto=true starts one whenever a citizen is attacked inside your claim and ends it after\n"
            + "  " + Emergency.AUTO_CLEAR_TICKS + " ticks without attacks. Templates can test check_condition condition=emergency.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static Order parse(JsonElement value) {
        JsonObject json = StrictJson.object(value, NAME, EXAMPLE);
        if (json.isEmpty()) throw StrictJson.invalid(NAME, "needs active, auto or both", EXAMPLE);
        StrictJson.onlyKeys(json, KEYS, NAME);
        Boolean active = json.has("active") ? StrictJson.bool(json.get("active"), NAME + " active", "\"active\":true") : null;
        String reason = json.has("reason") ? StrictJson.text(json.get("reason"), NAME + " reason", Emergency.MAX_REASON, "\"reason\":\"raid\"") : null;
        if (reason != null && !Boolean.TRUE.equals(active))
            throw StrictJson.invalid(NAME + " reason", "only goes with \"active\":true", "{\"active\":true,\"reason\":\"" + reason + "\"}");
        Boolean auto = json.has("auto") ? StrictJson.bool(json.get("auto"), NAME + " auto", "\"auto\":true") : null;
        return new Order(active, reason, auto);
    }
}
