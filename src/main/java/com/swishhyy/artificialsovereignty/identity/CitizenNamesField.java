package com.swishhyy.artificialsovereignty.identity;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.LinkedHashMap;
import java.util.Map;

/** The "citizenNames" decision field: personal names the King gives citizens, shown on their name tags. */
public final class CitizenNamesField implements DecisionField {
    public static final String NAME = "citizenNames";
    public static final int MAX_NAME = 24;
    public static final int MAX_ENTRIES = 32;

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"citizen UUID\":\"Aldric\",\"other UUID\":\"\"} gives citizens personal names (<=" + MAX_NAME
            + " chars, \"\" clears; at most " + MAX_ENTRIES + " per decision; unknown UUIDs are skipped). Shown on name tags after the title; cosmetic.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    /** Citizen UUID to name, or to null to clear. */
    public static Map<String, String> parse(JsonElement value) {
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException("citizenNames must be an object of citizen UUID to name");
        var object = value.getAsJsonObject();
        if (object.size() > MAX_ENTRIES) throw new IllegalArgumentException("citizenNames allows at most " + MAX_ENTRIES + " entries per decision");
        Map<String, String> names = new LinkedHashMap<>();
        for (var entry : object.entrySet()) {
            JsonElement name = entry.getValue();
            boolean clear = name.isJsonPrimitive() && name.getAsJsonPrimitive().isString() && name.getAsString().isBlank();
            names.put(entry.getKey(), clear ? null : KingdomIdentity.text(name, "citizenNames." + entry.getKey(), MAX_NAME));
        }
        return names;
    }
}
