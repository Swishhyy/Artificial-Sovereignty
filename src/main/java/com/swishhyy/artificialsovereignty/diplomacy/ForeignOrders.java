package com.swishhyy.artificialsovereignty.diplomacy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.players.JsonFields;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The validated "foreign" decision field. Treaty terms stay raw here because they are checked
 * against the treaty proposed in the same decision; everything else is fully validated.
 */
public record ForeignOrders(Map<String, JsonElement> terms, List<String> sanction, List<String> lift, Map<String, String> ambassadors) {
    public static final int MAX_TERMS = 4;
    public static final int MAX_SANCTION_ORDERS = 8;
    public static final int MAX_AMBASSADOR_ORDERS = 4;
    public static final String RECALL = "none";
    public static final String SUBJECT = "king:[^:\\s]{1,64}|player:[A-Za-z0-9_]{3,16}|player:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final String UUID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final Set<String> KEYS = Set.of("terms", "sanction", "lift", "ambassadors");

    public static ForeignOrders parse(JsonElement value) {
        JsonObject field = JsonFields.object(value, "foreign");
        JsonFields.onlyKeys(field, KEYS, "foreign");
        Map<String, JsonElement> terms = new LinkedHashMap<>();
        if (field.has("terms")) {
            JsonObject entries = JsonFields.object(field.get("terms"), "foreign.terms");
            if (entries.size() > MAX_TERMS) throw new IllegalArgumentException("foreign.terms allows at most " + MAX_TERMS + " treaties");
            for (var entry : entries.entrySet()) {
                if (!entry.getKey().matches("[a-zA-Z0-9_-]{1,32}"))
                    throw new IllegalArgumentException("foreign.terms keys are IDs of treaties you propose in this decision, got " + entry.getKey());
                JsonFields.object(entry.getValue(), "foreign.terms." + entry.getKey());
                terms.put(entry.getKey(), entry.getValue());
            }
        }
        List<String> sanction = field.has("sanction") ? JsonFields.strings(field.get("sanction"), "foreign.sanction", MAX_SANCTION_ORDERS, SUBJECT) : List.of();
        List<String> lift = field.has("lift") ? JsonFields.strings(field.get("lift"), "foreign.lift", MAX_SANCTION_ORDERS, SUBJECT) : List.of();
        for (String subject : sanction)
            if (lift.contains(subject)) throw new IllegalArgumentException("foreign: " + subject + " is both sanctioned and lifted");
        Map<String, String> ambassadors = new LinkedHashMap<>();
        if (field.has("ambassadors")) {
            JsonObject entries = JsonFields.object(field.get("ambassadors"), "foreign.ambassadors");
            if (entries.size() > MAX_AMBASSADOR_ORDERS)
                throw new IllegalArgumentException("foreign.ambassadors allows at most " + MAX_AMBASSADOR_ORDERS + " changes");
            for (var entry : entries.entrySet()) {
                if (!entry.getKey().matches("[^:\\s]{1,64}")) throw new IllegalArgumentException("foreign.ambassadors keys are King IDs");
                String citizen = JsonFields.text(entry.getValue(), "foreign.ambassadors." + entry.getKey(), 36);
                if (!citizen.equals(RECALL) && !citizen.matches(UUID))
                    throw new IllegalArgumentException("foreign.ambassadors." + entry.getKey() + " must be a citizen UUID or none");
                ambassadors.put(entry.getKey(), citizen);
            }
        }
        return new ForeignOrders(terms, sanction, lift, ambassadors);
    }
}
