package com.swishhyy.artificialsovereignty.logistics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** The "storage" decision field: name real containers inside the claim, or forget a name with "". */
public final class StorageField implements DecisionField {
    public static final String NAME = "storage";
    private static final Set<String> KEYS = Set.of("x", "y", "z", "category");

    /** A container to register; a null value in {@link #parse} means forget that name. */
    public record Site(int x, int y, int z, String category) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"granary\":{\"x\":10,\"y\":64,\"z\":-20,\"category\":\"food\"},\"old_chest\":\"\"}\n"
            + "  names a loaded container (chest, barrel, ...) inside your claim; \"\" forgets the name. At most "
            + StorageRegistry.MAX_SITES + " storages.\n"
            + "  Contents are counted only when a citizen visits (inventory_storage, haul, build_project); see the storage section.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    /** Names a "storage" value forgets; empty when the field is absent (its own validation reports bad values). */
    public static java.util.Set<String> forgotten(JsonElement value) {
        if (value == null) return java.util.Set.of();
        try {
            var names = new java.util.HashSet<String>();
            parse(value).forEach((name, site) -> { if (site == null) names.add(name); });
            return names;
        } catch (IllegalArgumentException invalid) {
            return java.util.Set.of();
        }
    }

    public static Map<String, Site> parse(JsonElement value) {
        JsonObject storages = JsonRead.object(value, NAME);
        if (storages.size() > StorageRegistry.MAX_SITES)
            throw new IllegalArgumentException(NAME + " allows at most " + StorageRegistry.MAX_SITES + " entries");
        Map<String, Site> sites = new LinkedHashMap<>();
        for (var entry : storages.entrySet()) {
            String name = entry.getKey();
            if (!JsonRead.NAME.matcher(name).matches()) throw new IllegalArgumentException("Invalid storage name " + name + "; use " + JsonRead.NAME);
            if (JsonRead.isString(entry.getValue()) && entry.getValue().getAsString().isEmpty()) {
                sites.put(name, null);
                continue;
            }
            JsonObject site = JsonRead.object(entry.getValue(), NAME + "." + name);
            JsonRead.onlyKeys(site, KEYS, NAME + "." + name);
            int[] position = JsonRead.position(site, NAME + "." + name);
            String category = site.has("category") ? JsonRead.matching(site.get("category"), NAME + "." + name + ".category", JsonRead.NAME) : null;
            sites.put(name, new Site(position[0], position[1], position[2], category));
        }
        return sites;
    }
}
