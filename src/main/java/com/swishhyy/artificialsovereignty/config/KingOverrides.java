package com.swishhyy.artificialsovereignty.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

/**
 * Per-King overrides of global settings files, in config/artificial-sovereignty/king-overrides.json:
 * {@code {"kings": {"north": {"succession": {"mode": "designated_heir"}, "players": {"allowTrading": false}}}}}.
 * Each override replaces scalar fields of the global file for that King only; the merged result is
 * validated exactly like the global file. Only sections whose consumers know the King are accepted.
 */
public record KingOverrides(Map<String, Map<String, JsonObject>> kings) implements SettingsFile.Validated {
    public static final String FILE_NAME = "king-overrides.json";
    public static final String SUCCESSION = "succession";
    public static final String PLAYERS = "players";
    public static final Set<String> SECTIONS = Set.of(SUCCESSION, PLAYERS);
    private static final int MAX_KINGS = 64;
    private static final String KING_ID = "[a-zA-Z0-9_-]{1,40}";
    private static final Gson GSON = new Gson();
    // shortcut: process-wide like PlayerSettings.active(); decision handlers have no game access.
    private static volatile KingOverrides active = defaults();

    public KingOverrides {
        // Not Map.copyOf: a null entry must reach validate() and be reported, not fail inside Gson.
        kings = kings == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(kings));
    }

    public static KingOverrides defaults() {
        return new KingOverrides(Map.of());
    }

    public static KingOverrides load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, KingOverrides.class, KingOverrides::defaults);
    }

    public static KingOverrides active() {
        return active;
    }

    public static void activate(KingOverrides overrides) {
        active = overrides;
    }

    @Override public void validate() {
        if (kings.size() > MAX_KINGS) throw new IllegalArgumentException("At most " + MAX_KINGS + " Kings may have overrides");
        for (var king : kings.entrySet()) {
            if (king.getKey() == null || !king.getKey().matches(KING_ID))
                throw new IllegalArgumentException("Override King IDs use 1-40 letters, numbers, _ or -");
            if (king.getValue() == null) throw new IllegalArgumentException("Overrides of " + king.getKey() + " must be an object");
            for (var section : king.getValue().entrySet()) {
                if (!SECTIONS.contains(section.getKey()))
                    throw new IllegalArgumentException("King " + king.getKey() + " overrides unknown section " + section.getKey()
                        + "; per-King sections: " + SECTIONS.stream().sorted().toList());
                if (section.getValue() == null) throw new IllegalArgumentException("Section " + section.getKey() + " must be an object");
            }
        }
    }

    /**
     * Checks every override of {@code section} against the global settings it would modify, so a bad
     * override is reported at load or reload, never later during play.
     */
    public <T extends SettingsFile.Validated> void check(String section, T global, Class<T> type) {
        for (String king : kings.keySet()) resolve(king, section, global, type);
    }

    /** {@code global} with this King's overrides of {@code section} applied, or {@code global} itself when it has none. */
    public <T extends SettingsFile.Validated> T resolve(String kingId, String section, T global, Class<T> type) {
        JsonObject override = kings.getOrDefault(kingId, Map.of()).get(section);
        if (override == null || override.isEmpty()) return global;
        JsonObject merged = GSON.toJsonTree(global).getAsJsonObject();
        for (var field : override.entrySet()) {
            JsonElement current = merged.get(field.getKey());
            if (current == null || !current.isJsonPrimitive() || !field.getValue().isJsonPrimitive())
                throw new IllegalArgumentException("King " + kingId + " " + section + " override '" + field.getKey()
                    + "' is not a single-value setting of " + section);
            merged.add(field.getKey(), field.getValue());
        }
        // Read from text, not the tree: the tree reader would silently truncate 1.5 into an int field.
        T resolved = GSON.fromJson(GSON.toJson(merged), type);
        try {
            resolved.validate();
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("King " + kingId + " " + section + " override: " + invalid.getMessage(), invalid);
        }
        return resolved;
    }
}
