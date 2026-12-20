package com.swishhyy.artificialsovereignty.world.admin;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Unsaved edits of the local settings files, for the Mod Menu configuration screen before a world is
 * open. Every file is held as its JSON tree; values change in the tree only, and Save validates each
 * changed file with its own {@code validate()} before anything is written. A file that failed to load
 * stays read-only, so the editor never replaces it.
 *
 * <p>Only single values change here. Lists and maps (protected areas, CLI commands, fallbacks, prices,
 * starting items) stay file-only and are kept as they are, including by Reset.
 */
public final class LocalSettingsDraft {
    public static final int MAX_VALUE_CHARS = 256;
    private static final int MAX_KINGS = 64;
    private static final String KINGS = "kings";
    private static final String KING_ID = "id";
    private static final String KEY_VARIABLE = "apiKeyEnvironmentVariable";
    private static final String ENDPOINT = "endpoint";
    private static final Pattern KING_ID_PATTERN = Pattern.compile("[a-zA-Z0-9_-]{1,40}");
    /** Same rule as fallback providers: a variable name, so a pasted key is rejected instead of saved. */
    private static final Pattern ENVIRONMENT_VARIABLE = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,127}");
    private static final Gson GSON = new Gson();

    private static final class FileDraft {
        final SettingsScopes.Scope<?> scope;
        final String loadError;
        final JsonObject defaults;
        JsonObject tree;
        boolean changed;

        FileDraft(SettingsScopes.Scope<?> scope, JsonObject tree, String loadError) {
            this.scope = scope;
            this.tree = tree;
            this.loadError = loadError;
            this.defaults = GSON.toJsonTree(scope.defaults().get()).getAsJsonObject();
        }
    }

    private final Path directory;
    private final Map<String, FileDraft> files = new LinkedHashMap<>();

    private LocalSettingsDraft(Path directory) {
        this.directory = directory;
    }

    /** Reads every editable file in force; one that fails is reported, not reset. Missing files get defaults. */
    public static LocalSettingsDraft load(Path directory) {
        var draft = new LocalSettingsDraft(directory);
        for (var scope : SettingsCategory.scopes()) {
            FileDraft file;
            try {
                file = new FileDraft(scope, GSON.toJsonTree(scope.load(directory)).getAsJsonObject(), null);
            } catch (RuntimeException invalid) { // any load failure (including a validate() bug) leaves the file read-only
                file = new FileDraft(scope, null, invalid.getMessage() == null ? SettingsFile.reason(invalid) : invalid.getMessage());
            }
            draft.files.put(scope.name(), file);
        }
        draft.fillOptionalKingFields();
        return draft;
    }

    /**
     * Gson leaves out null fields, so a hand-written King without a key variable or a CLI King without an
     * endpoint would show no such field. They read as empty text, which the record treats the same way.
     */
    private void fillOptionalKingFields() {
        JsonArray kings = kings(false);
        if (kings == null) return;
        for (JsonElement king : kings)
            for (String field : List.of(KEY_VARIABLE, ENDPOINT))
                if (!king.getAsJsonObject().has(field)) king.getAsJsonObject().addProperty(field, "");
    }

    /** The file of a scope, such as providers.json. */
    public String fileName(String scope) {
        return file(scope).scope.fileName();
    }

    /** Why the file could not be read, or null when it loaded. */
    public String loadError(String scope) {
        return file(scope).loadError;
    }

    public List<String> scopeNames() {
        return List.copyOf(files.keySet());
    }

    public boolean changed() {
        return files.values().stream().anyMatch(file -> file.changed);
    }

    /** Single values of a section as the draft holds them; empty when its file failed to load. */
    public Map<String, String> values(SettingsCategory.Section section) {
        JsonObject object = object(section, false);
        return object == null ? Map.of() : scalars(object);
    }

    /** Default single values of a section, for tooltips. */
    public Map<String, String> defaults(SettingsCategory.Section section) {
        FileDraft file = file(section.scopeName());
        JsonObject object = section.member() == null ? file.defaults : file.defaults.getAsJsonObject(section.member());
        return object == null ? Map.of() : scalars(object);
    }

    /**
     * Sets one single value from text: booleans take true/false, numbers must parse, text is taken as is.
     * Whether the file as a whole is valid is checked by {@link #problem} and on save.
     */
    public void set(SettingsCategory.Section section, String field, String value) {
        put(object(section, true), field, value);
        file(section.scopeName()).changed = true;
    }

    /** Restores the section's single values to their defaults; lists and maps in the file are kept. */
    public void reset(SettingsCategory.Section section) {
        JsonObject object = object(section, true);
        for (var entry : object.entrySet().stream().toList()) {
            JsonElement original = defaultValue(section, entry.getKey());
            if (entry.getValue().isJsonPrimitive() && original != null) object.add(entry.getKey(), original.deepCopy());
        }
        file(section.scopeName()).changed = true;
    }

    public List<String> kingIds() {
        JsonArray kings = kings(false);
        var ids = new ArrayList<String>();
        if (kings != null) for (JsonElement king : kings) ids.add(king.getAsJsonObject().get(KING_ID).getAsString());
        return ids;
    }

    /** The named fields of a King, in the order given; fields the King does not have are skipped. */
    public Map<String, String> kingValues(String id, List<String> fields) {
        Map<String, String> all = scalars(king(id));
        var values = new LinkedHashMap<String, String>();
        for (String field : fields) if (all.containsKey(field)) values.put(field, all.get(field));
        return values;
    }

    public void setKing(String id, String field, String value) {
        if (KING_ID.equals(field)) throw new IllegalArgumentException("A King's ID cannot change; add a new King instead");
        put(king(id), field, value);
        file(SettingsCategory.CONFIG_SCOPE).changed = true;
    }

    /** Adds a disabled King with the example King's settings, as /sovereignty addking does. */
    public void addKing(String id) {
        JsonArray kings = kings(true);
        if (id == null || !KING_ID_PATTERN.matcher(id).matches())
            throw new IllegalArgumentException("King IDs use 1-40 letters, numbers, _ or -");
        if (kingIds().contains(id)) throw new IllegalArgumentException("King " + id + " already exists");
        if (kings.size() >= MAX_KINGS) throw new IllegalArgumentException("At most " + MAX_KINGS + " Kings");
        JsonObject king = GSON.toJsonTree(ModConfiguration.defaults().kings().getFirst()).getAsJsonObject();
        king.addProperty(KING_ID, id);
        king.addProperty("enabled", false);
        kings.add(king);
        file(SettingsCategory.CONFIG_SCOPE).changed = true;
    }

    /** Removes a King from config.json; worlds that already hold its kingdom keep their saved state. */
    public void removeKing(String id) {
        JsonArray kings = kings(true);
        kings.remove(king(id));
        file(SettingsCategory.CONFIG_SCOPE).changed = true;
    }

    /** "set", "unset" or "not used" for the King's key variable in this process's environment; never the value. */
    public String keyStatus(String id) {
        JsonElement variable = king(id).get(KEY_VARIABLE);
        String name = variable == null || !variable.isJsonPrimitive() ? "" : variable.getAsString();
        if (name.isBlank()) return "not used";
        if (!ENVIRONMENT_VARIABLE.matcher(name).matches()) return "invalid name";
        String value = System.getenv(name);
        return value == null || value.isBlank() ? "unset" : "set";
    }

    /** The King as the draft would save it, for a connectivity test; throws with the reason when config.json is invalid. */
    public ModConfiguration.King validatedKing(String id) {
        return configuration().kings().stream().filter(king -> king.id().equals(id)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unknown King " + id));
    }

    /** Why the scope's file would be rejected as it now stands, or null when it is valid. */
    public String problem(String scope) {
        FileDraft file = file(scope);
        if (file.loadError != null) return file.loadError;
        try {
            materialize(file);
            return null;
        } catch (IllegalArgumentException | JsonParseException invalid) {
            return invalid.getMessage() == null ? invalid.getClass().getSimpleName() : invalid.getMessage();
        }
    }

    /** The draft configuration with its Kings, validated; throws with the reason when it is invalid. */
    public ModConfiguration configuration() {
        FileDraft file = file(SettingsCategory.CONFIG_SCOPE);
        if (file.loadError != null) throw new IllegalArgumentException(file.loadError);
        return (ModConfiguration) materialize(file);
    }

    /**
     * Writes every changed file, or none: when any changed file is invalid, the problems are returned
     * ("file: reason") and nothing is written.
     */
    public List<String> save() throws IOException {
        var problems = new ArrayList<String>();
        var ready = new ArrayList<Map.Entry<FileDraft, SettingsFile.Validated>>();
        for (FileDraft file : files.values()) {
            if (!file.changed) continue;
            String problem = problem(file.scope.name());
            if (problem != null) problems.add(file.scope.fileName() + ": " + problem);
            else ready.add(Map.entry(file, materialize(file)));
        }
        if (!problems.isEmpty()) return problems;
        for (var entry : ready) {
            SettingsFile.save(directory, entry.getKey().scope.fileName(), entry.getValue());
            entry.getKey().changed = false;
        }
        return List.of();
    }

    private FileDraft file(String scope) {
        FileDraft file = files.get(scope);
        if (file == null) throw new IllegalArgumentException("Unknown settings scope " + scope);
        return file;
    }

    private JsonObject object(SettingsCategory.Section section, boolean forEdit) {
        FileDraft file = file(section.scopeName());
        if (file.tree == null) {
            if (forEdit) throw new IllegalArgumentException(file.scope.fileName() + " failed to load and is read-only: " + file.loadError);
            return null;
        }
        if (section.member() == null) return file.tree;
        JsonElement member = file.tree.get(section.member());
        if (member == null || !member.isJsonObject()) throw new IllegalArgumentException("No section " + section.member());
        return member.getAsJsonObject();
    }

    private JsonElement defaultValue(SettingsCategory.Section section, String field) {
        FileDraft file = file(section.scopeName());
        JsonObject object = section.member() == null ? file.defaults : file.defaults.getAsJsonObject(section.member());
        return object == null ? null : object.get(field);
    }

    private JsonArray kings(boolean forEdit) {
        FileDraft file = file(SettingsCategory.CONFIG_SCOPE);
        if (file.tree == null) {
            if (forEdit) throw new IllegalArgumentException(file.scope.fileName() + " failed to load and is read-only: " + file.loadError);
            return null;
        }
        return file.tree.getAsJsonArray(KINGS);
    }

    private JsonObject king(String id) {
        JsonArray kings = kings(true);
        for (JsonElement king : kings)
            if (king.getAsJsonObject().get(KING_ID).getAsString().equals(id)) return king.getAsJsonObject();
        throw new IllegalArgumentException("Unknown King " + id);
    }

    private static SettingsFile.Validated materialize(FileDraft file) {
        // Read from text, not the tree: the tree reader would silently truncate 1.5 into an int field.
        SettingsFile.Validated settings = GSON.fromJson(GSON.toJson(file.tree), file.scope.type());
        if (settings == null) throw new IllegalArgumentException("Empty settings");
        settings.validate();
        if (settings instanceof ModConfiguration configuration) requireVariableNames(configuration);
        return settings;
    }

    private static void requireVariableNames(ModConfiguration configuration) {
        for (var king : configuration.kings()) {
            String name = king.apiKeyEnvironmentVariable();
            if (name != null && !name.isEmpty() && !ENVIRONMENT_VARIABLE.matcher(name).matches())
                throw new IllegalArgumentException("King " + king.id() + ": " + KEY_VARIABLE
                    + " must be the NAME of an environment variable (such as OPENAI_API_KEY), never the key itself");
        }
    }

    private static void put(JsonObject object, String field, String value) {
        JsonElement existing = object.get(field);
        if (existing == null || !existing.isJsonPrimitive())
            throw new IllegalArgumentException("Unknown or file-only setting " + field);
        if (value == null || value.length() > MAX_VALUE_CHARS || value.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException(field + " must be at most " + MAX_VALUE_CHARS + " printable characters");
        object.add(field, parse(existing.getAsJsonPrimitive(), field, value.strip()));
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

    private static Map<String, String> scalars(JsonObject object) {
        var fields = new LinkedHashMap<String, String>();
        for (var entry : object.entrySet())
            if (entry.getValue().isJsonPrimitive()) fields.put(entry.getKey(), entry.getValue().getAsString());
        return fields;
    }
}
