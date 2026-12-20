package com.swishhyy.artificialsovereignty.library;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses the "adopt" decision field against a library: each entry names a library job or building, optionally a new
 * id ("as") and values for its declared parameters. The result is the King's own copy, validated like a design it
 * wrote itself. Minecraft-free.
 */
public final class Adoption {
    public record Adopted(String libraryId, BehaviorMachine job, Blueprint building) {}

    public static final int MAX_PER_DECISION = 8;
    static final int MAX_VALUE = 64;
    static final String RENAME = "as";
    private static final Gson GSON = new Gson();

    private Adoption() {}

    public static List<Adopted> parse(JsonElement value, StarterLibrary library) {
        if (value == null || !value.isJsonObject())
            throw new IllegalArgumentException("Field 'adopt' must be an object such as {\"farmer\":{\"storage\":\"granary\"}}");
        JsonObject orders = value.getAsJsonObject();
        if (orders.size() > MAX_PER_DECISION)
            throw new IllegalArgumentException("adopt: at most " + MAX_PER_DECISION + " entries per decision");
        List<Adopted> adopted = new ArrayList<>();
        for (var entry : orders.entrySet()) {
            String id = entry.getKey();
            if (!entry.getValue().isJsonObject())
                throw new IllegalArgumentException("adopt." + id + " must be an object of values, e.g. {} or {\"as\":\"my_name\"}");
            Map<String, String> values = new LinkedHashMap<>();
            for (var field : entry.getValue().getAsJsonObject().entrySet()) {
                if (!field.getValue().isJsonPrimitive())
                    throw new IllegalArgumentException("adopt." + id + "." + field.getKey() + " must be a text value");
                String text = field.getValue().getAsString().strip();
                if (text.isEmpty() || text.length() > MAX_VALUE)
                    throw new IllegalArgumentException("adopt." + id + "." + field.getKey() + " must be 1-" + MAX_VALUE + " characters");
                values.put(field.getKey(), text);
            }
            String newId = values.getOrDefault(RENAME, id);
            values.remove(RENAME);
            if (!Blueprint.ID.matcher(newId).matches())
                throw new IllegalArgumentException("adopt." + id + ".as must be 1-64 letters, digits, '_' or '-'");
            StarterLibrary.Job job = library.jobs().get(id);
            StarterLibrary.Building building = library.buildings().get(id);
            if (job != null) adopted.add(new Adopted(id, job(job.machine(), newId, values), null));
            else if (building != null) adopted.add(new Adopted(id, null, building(building.blueprint(), newId, values)));
            else throw new IllegalArgumentException("adopt: the library has no job or building called " + id
                + "; jobs " + library.jobs().keySet() + ", buildings " + library.buildings().keySet());
        }
        return adopted;
    }

    private static BehaviorMachine job(BehaviorMachine source, String id, Map<String, String> values) {
        Map<String, String> parameters = new LinkedHashMap<>(source.parametersOrEmpty());
        for (var value : values.entrySet()) {
            if (!parameters.containsKey(value.getKey()))
                throw new IllegalArgumentException("adopt." + source.id() + " has no value '" + value.getKey() + "'; it takes "
                    + parameters.keySet() + " and optionally \"as\"");
            parameters.put(value.getKey(), value.getValue());
        }
        JsonObject tree = GSON.toJsonTree(source).getAsJsonObject();
        tree.addProperty("id", id);
        tree.add("parameters", GSON.toJsonTree(parameters));
        return BehaviorMachine.parse(tree.toString());
    }

    private static Blueprint building(Blueprint source, String id, Map<String, String> values) {
        Map<String, String> params = new LinkedHashMap<>(source.paramsOrEmpty());
        for (var value : values.entrySet()) {
            if (!params.containsKey(value.getKey()))
                throw new IllegalArgumentException("adopt." + source.id() + " has no value '" + value.getKey() + "'; it takes "
                    + params.keySet() + " and optionally \"as\"");
            params.put(value.getKey(), value.getValue());
        }
        Blueprint copy = new Blueprint(id, source.blocks(), params, source.parts());
        Blueprint.validate(copy);
        return copy;
    }
}
