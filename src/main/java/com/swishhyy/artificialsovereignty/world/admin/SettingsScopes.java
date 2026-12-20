package com.swishhyy.artificialsovereignty.world.admin;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.swishhyy.artificialsovereignty.config.SettingsFile;
import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.performance.PerformanceSettings;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.housing.HousingSettings;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Settings files an operator may edit from the panel, one scalar value at a time. Only fields that
 * already hold a single value can change; maps and lists (such as provider fallbacks, which name
 * credential variables) stay file-only.
 */
public final class SettingsScopes {
    /** A settings file under one panel scope name. */
    public record Scope<T extends SettingsFile.Validated>(String name, String fileName, Class<T> type, Supplier<T> defaults) {
        public T load(Path directory) {
            return SettingsFile.load(directory, fileName, type, defaults);
        }

        /** Reads the file in force, changes one value, validates and writes it back to the same file. */
        public void edit(Path directory, String field, String value) throws IOException {
            T current = load(directory);
            SettingsFile.save(directory, fileName, SettingsScopes.edit(current, type, field, value));
        }
    }

    public static final List<Scope<?>> FILES = List.of(
        new Scope<>("providers", ProviderSettings.FILE_NAME, ProviderSettings.class, ProviderSettings::defaults),
        new Scope<>("performance", PerformanceSettings.FILE_NAME, PerformanceSettings.class, PerformanceSettings::defaults),
        new Scope<>("players", PlayerSettings.FILE_NAME, PlayerSettings.class, PlayerSettings::defaults),
        new Scope<>("housing", HousingSettings.FILE_NAME, HousingSettings.class, HousingSettings::defaults),
        new Scope<>("succession", SuccessionSettings.FILE_NAME, SuccessionSettings.class, SuccessionSettings::defaults),
        new Scope<>("governance", GovernanceSettings.FILE, GovernanceSettings.class, GovernanceSettings::defaults),
        new Scope<>("settlement", com.swishhyy.artificialsovereignty.world.settlement.SettlementSettings.FILE_NAME,
            com.swishhyy.artificialsovereignty.world.settlement.SettlementSettings.class,
            com.swishhyy.artificialsovereignty.world.settlement.SettlementSettings::defaults),
        new Scope<>("retaliation", com.swishhyy.artificialsovereignty.governance.RetaliationSettings.FILE_NAME, com.swishhyy.artificialsovereignty.governance.RetaliationSettings.class, com.swishhyy.artificialsovereignty.governance.RetaliationSettings::defaults),
        new Scope<>("loading", com.swishhyy.artificialsovereignty.world.loading.LoadingSettings.FILE_NAME, com.swishhyy.artificialsovereignty.world.loading.LoadingSettings.class, com.swishhyy.artificialsovereignty.world.loading.LoadingSettings::defaults),
        new Scope<>("memory", com.swishhyy.artificialsovereignty.memory.MemorySettings.FILE_NAME,
            com.swishhyy.artificialsovereignty.memory.MemorySettings.class,
            com.swishhyy.artificialsovereignty.memory.MemorySettings::defaults),
        new Scope<>("goals", com.swishhyy.artificialsovereignty.world.settlement.GoalSettings.FILE_NAME,
            com.swishhyy.artificialsovereignty.world.settlement.GoalSettings.class,
            com.swishhyy.artificialsovereignty.world.settlement.GoalSettings::defaults),
        new Scope<>("survival", com.swishhyy.artificialsovereignty.world.survival.SurvivalSettings.FILE_NAME,
            com.swishhyy.artificialsovereignty.world.survival.SurvivalSettings.class,
            com.swishhyy.artificialsovereignty.world.survival.SurvivalSettings::defaults));
    /** Field shown instead of a scope's values when its file cannot be loaded. */
    public static final String ERROR = "load error";
    private static final Gson GSON = new Gson();

    private SettingsScopes() {}

    /**
     * Single-value settings of every scope as its file in force holds them. A file that fails to load
     * shows its error under {@link #ERROR} instead, so one bad file never hides the others.
     */
    public static Map<String, Map<String, String>> read(Path directory) {
        var scopes = new LinkedHashMap<String, Map<String, String>>();
        for (Scope<?> scope : FILES) {
            try {
                scopes.put(scope.name(), scalars(scope.load(directory)));
            } catch (IllegalStateException invalid) {
                scopes.put(scope.name(), Map.of(ERROR, AdminText.clip(SettingsFile.reason(invalid), AdminSnapshotBuilder.FIELD_CHARS)));
            }
        }
        return scopes;
    }

    public static Optional<Scope<?>> file(String name) {
        return FILES.stream().filter(scope -> scope.name().equals(name)).findFirst();
    }

    /**
     * {@code current} with one existing single-value field set from text: booleans take true/false,
     * numbers must fit the field's type, text is taken as is. The result is validated.
     *
     * @throws IllegalArgumentException for unknown or non-scalar fields, unparsable or invalid values
     */
    public static <T extends SettingsFile.Validated> T edit(T current, Class<T> type, String field, String value) {
        JsonObject tree = GSON.toJsonTree(current).getAsJsonObject();
        JsonElement existing = tree.get(field);
        if (existing == null || !existing.isJsonPrimitive())
            throw new IllegalArgumentException("Unknown or file-only setting " + field);
        tree.add(field, parse(existing.getAsJsonPrimitive(), field, value));
        T next;
        try {
            // Read from text, not the tree: the tree reader would silently truncate 1.5 into an int field.
            next = GSON.fromJson(GSON.toJson(tree), type);
        } catch (JsonParseException mismatch) {
            throw new IllegalArgumentException("Invalid value for " + field, mismatch);
        }
        next.validate();
        return next;
    }

    private static JsonPrimitive parse(JsonPrimitive existing, String field, String value) {
        if (existing.isBoolean()) {
            if (!value.equals("true") && !value.equals("false")) throw new IllegalArgumentException(field + " expects true or false");
            return new JsonPrimitive(Boolean.parseBoolean(value));
        }
        if (existing.isNumber()) {
            try {
                return new JsonPrimitive(new BigDecimal(value));
            } catch (NumberFormatException notNumber) {
                throw new IllegalArgumentException(field + " expects a number");
            }
        }
        return new JsonPrimitive(value);
    }

    /** A settings record's single values as text, the way its file shows them. */
    static java.util.Map<String, String> scalars(Object source) {
        var fields = new java.util.LinkedHashMap<String, String>();
        for (var entry : new com.google.gson.Gson().toJsonTree(source).getAsJsonObject().entrySet())
            if (entry.getValue().isJsonPrimitive())
                fields.put(entry.getKey(), AdminText.clip(entry.getValue().getAsString(), AdminSnapshotBuilder.FIELD_CHARS));
        return fields;
    }
}
