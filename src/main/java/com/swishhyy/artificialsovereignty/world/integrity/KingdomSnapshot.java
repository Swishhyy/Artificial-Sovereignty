package com.swishhyy.artificialsovereignty.world.integrity;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.InstanceCreator;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.HashMap;
import java.util.Map;

/**
 * The saved form of every kingdom, taken before a decision mutates anything and written back over the
 * same objects if applying it fails, so a decision never half-applies (treaties and war notices touch
 * other kingdoms too). Restoring keeps each {@link KingdomState} instance, which callers hold, and its
 * transient fields; nested objects are rebuilt as on a reload, so citizens restart their current step.
 */
public final class KingdomSnapshot {
    // serializeNulls so a field the decision filled in (e.g. a lazily created record) is cleared again.
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private final Map<String, String> saved;

    private KingdomSnapshot(Map<String, String> saved) {
        this.saved = saved;
    }

    public static KingdomSnapshot capture(Map<String, KingdomState> kingdoms) {
        Map<String, String> saved = new HashMap<>();
        for (var entry : kingdoms.entrySet()) saved.put(entry.getKey(), GSON.toJson(entry.getValue()));
        return new KingdomSnapshot(saved);
    }

    /** Writes the captured fields back into the live kingdom objects. */
    public void restore(Map<String, KingdomState> kingdoms) {
        for (var entry : kingdoms.entrySet()) {
            String json = saved.get(entry.getKey());
            if (json == null) continue;
            KingdomState live = entry.getValue();
            new GsonBuilder().serializeNulls()
                .registerTypeAdapter(KingdomState.class, (InstanceCreator<KingdomState>) type -> live)
                .create().fromJson(json, KingdomState.class);
        }
    }
}
