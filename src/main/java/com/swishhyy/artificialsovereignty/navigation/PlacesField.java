package com.swishhyy.artificialsovereignty.navigation;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.Set;

/** The "places" decision field: name or forget positions in the kingdom's geography memory. */
public final class PlacesField implements DecisionField {
    public static final String NAME = "places";
    private static final String NAME_PATTERN = "[a-z0-9_-]{1,32}";
    private static final String DIMENSION_PATTERN = "[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,64}";
    private static final Set<String> KEYS = Set.of("x", "y", "z", "dimension", "note");
    private static final int MAX_HORIZONTAL = 30_000_000;
    private static final int MAX_VERTICAL = 2_048;
    public static final int MAX_NOTE = 120;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String reference() {
        return "{\"home\":{\"x\":10,\"y\":64,\"z\":-20,\"dimension\":\"minecraft:overworld\",\"note\":\"granary\"},\"old\":\"\"}\n"
            + "  names (lowercase a-z0-9_-) or, with \"\", forgets places; dimension defaults to yours. At most "
            + GeographyMemory.MAX_PLACES + " places. Citizens can use travel place=<name>.";
    }

    @Override
    public void validate(JsonElement value) {
        if (!value.isJsonObject()) throw new IllegalArgumentException("places must be an object of name to position or \"\"");
        JsonObject places = value.getAsJsonObject();
        if (places.size() > GeographyMemory.MAX_PLACES) throw new IllegalArgumentException("Too many places in one decision");
        for (var entry : places.entrySet()) {
            String name = entry.getKey();
            if (!name.matches(NAME_PATTERN)) throw new IllegalArgumentException("Invalid place name " + name + "; use " + NAME_PATTERN);
            JsonElement place = entry.getValue();
            if (isForget(place)) continue;
            if (!place.isJsonObject()) throw new IllegalArgumentException("Place " + name + " must be {x,y,z} or \"\" to forget");
            JsonObject fields = place.getAsJsonObject();
            for (String key : fields.keySet())
                if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown key " + key + " in place " + name);
            coordinate(fields, "x", MAX_HORIZONTAL, name);
            coordinate(fields, "y", MAX_VERTICAL, name);
            coordinate(fields, "z", MAX_HORIZONTAL, name);
            if (fields.has("dimension") && !(isString(fields.get("dimension")) && fields.get("dimension").getAsString().matches(DIMENSION_PATTERN)))
                throw new IllegalArgumentException("Invalid dimension in place " + name);
            if (fields.has("note") && !(isString(fields.get("note")) && fields.get("note").getAsString().length() <= MAX_NOTE))
                throw new IllegalArgumentException("Note of place " + name + " must be text up to " + MAX_NOTE + " characters");
        }
    }

    public static boolean isForget(JsonElement place) {
        return isString(place) && place.getAsString().isEmpty();
    }

    private static boolean isString(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    private static void coordinate(JsonObject fields, String key, int limit, String name) {
        JsonElement value = fields.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
            || value.getAsDouble() != Math.rint(value.getAsDouble()) || Math.abs(value.getAsDouble()) > limit)
            throw new IllegalArgumentException("Place " + name + " needs integer " + key + " within ±" + limit);
    }
}
