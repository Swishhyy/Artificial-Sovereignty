package com.swishhyy.artificialsovereignty.governance;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The validated "justice" field: players to pardon and criminal records to erase. */
public record JusticeOrders(List<String> pardon, List<String> clear) {
    public static final int MAX_SUBJECTS = 16;
    private static final Set<String> KEYS = Set.of("pardon", "clear");

    public static JusticeOrders parse(JsonElement value) {
        if (!value.isJsonObject()) throw new IllegalArgumentException("justice must be an object");
        JsonObject object = value.getAsJsonObject();
        for (String key : object.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown justice key " + key);
        return new JusticeOrders(subjects(object, "pardon"), subjects(object, "clear"));
    }

    private static List<String> subjects(JsonObject object, String key) {
        if (!object.has(key)) return List.of();
        if (!object.get(key).isJsonArray()) throw new IllegalArgumentException("justice." + key + " must be an array");
        var array = object.getAsJsonArray(key);
        if (array.size() > MAX_SUBJECTS) throw new IllegalArgumentException("At most " + MAX_SUBJECTS + " justice." + key + " entries");
        List<String> subjects = new ArrayList<>();
        for (JsonElement element : array) subjects.add(DecisionJson.identifier(element, "justice." + key + " entry"));
        return subjects;
    }

    /** Resolves every subject to a UUID with a record, or throws naming the first unknown one. */
    public static List<String> resolve(Justice justice, List<String> subjects) {
        List<String> uuids = new ArrayList<>();
        for (String subject : subjects) {
            String uuid = justice.resolve(subject);
            if (uuid == null) throw new IllegalArgumentException("No criminal record for " + subject);
            uuids.add(uuid);
        }
        return uuids;
    }
}
