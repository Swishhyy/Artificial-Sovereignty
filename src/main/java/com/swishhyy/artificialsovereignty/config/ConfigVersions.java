package com.swishhyy.artificialsovereignty.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Format versions of the files in config/artificial-sovereignty/. A file without {@value #KEY} is
 * version 0 (written before versioning). Migrations run on the JSON tree, so keys this build does
 * not know are kept, and a file from a newer build is refused rather than silently downgraded.
 */
public final class ConfigVersions {
    public static final String KEY = "configVersion";
    /** Step {@code i} turns a version-{@code i} tree into version {@code i + 1}. */
    private static final List<UnaryOperator<JsonObject>> STEPS = List.of(
        // 0 -> 1: versioning introduced; content already matches version 1.
        tree -> tree);
    public static final int CURRENT = STEPS.size();

    /** A tree brought to {@link #CURRENT}, and the version it was read at. */
    public record Migrated(JsonObject tree, int fromVersion) {
        public boolean changed() { return fromVersion != CURRENT; }
    }

    private ConfigVersions() {}

    /** @throws IllegalArgumentException for a non-object, a malformed version or a version newer than {@link #CURRENT} */
    public static Migrated migrate(JsonElement parsed) {
        if (parsed == null || !parsed.isJsonObject()) throw new IllegalArgumentException("expected a JSON object");
        JsonObject tree = parsed.getAsJsonObject().deepCopy();
        int version = version(tree);
        if (version > CURRENT) throw new IllegalArgumentException(KEY + " " + version
            + " was written by a newer Artificial Sovereignty (this build reads up to " + CURRENT + "); refusing to downgrade it");
        for (int step = version; step < CURRENT; step++) tree = STEPS.get(step).apply(tree);
        tree.addProperty(KEY, CURRENT);
        return new Migrated(tree, version);
    }

    private static int version(JsonObject tree) {
        JsonElement value = tree.get(KEY);
        if (value == null) return 0;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(KEY + " must be a whole number");
        double number = value.getAsDouble();
        if (number < 0 || number != Math.rint(number)) throw new IllegalArgumentException(KEY + " must be a whole number >= 0");
        return (int) number;
    }
}
