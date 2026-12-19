package com.swishhyy.artificialsovereignty.world.succession;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** "succession": heir, royal family and granting a settlement independence. Minecraft-free structural validation. */
public final class SuccessionField implements DecisionField {
    public static final String NAME = "succession";
    public static final int MAX_FAMILY = 8;
    public static final int MAX_SECEDING = 32;
    public static final int MIN_INDEPENDENT_RADIUS = 8;
    public static final int MAX_INDEPENDENT_RADIUS = 32;
    private static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern KING = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Set<String> KEYS = Set.of("heir", "family", "independence");

    /** A settlement the King releases: its ruler, the citizens who go with it and the radius of its claim around the ruler. */
    public record Independence(String slot, String ruler, List<String> citizens, int radius) {}

    /** {@code heirGiven} distinguishes an absent heir from {"heir":null}; family is null when absent. */
    public record Orders(boolean heirGiven, String heir, List<String> family, Independence independence) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"heir\":\"citizen UUID\"|null,\"family\":[\"citizen UUID\"],\"independence\":{\"slot\":\"king_id\",\"ruler\":\"UUID\",\"citizens\":[\"UUID\"],\"radius\":16}}\n"
            + "  Any subset. heir designates (null clears) your heir; family (at most " + MAX_FAMILY + ", [] clears) names royal family in order\n"
            + "  of precedence. Which of them counts depends on the server's succession mode (shown after your first succession).\n"
            + "  independence releases a settlement as a new kingdom when the server allows secession: ruler (loaded, one of your\n"
            + "  citizens) is crowned under a vacant reserved King slot listed in your succession observation, the listed citizens\n"
            + "  leave with it, and a square of half-width " + MIN_INDEPENDENT_RADIUS + "-" + MAX_INDEPENDENT_RADIUS
            + " around the ruler, which must lie inside your claim, becomes theirs. It cannot be undone except by a merge accord.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static Orders parse(JsonElement value) {
        if (!value.isJsonObject() || value.getAsJsonObject().isEmpty())
            throw new IllegalArgumentException("succession must be an object with heir, family and/or independence");
        JsonObject json = value.getAsJsonObject();
        for (String key : json.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("succession has unknown key " + key + "; allowed " + KEYS);
        String heir = json.has("heir") ? heirValue(json.get("heir")) : null;
        List<String> family = json.has("family") ? uuids(json.get("family"), "succession.family", MAX_FAMILY) : null;
        Independence independence = json.has("independence") ? independence(json.get("independence")) : null;
        return new Orders(json.has("heir"), heir, family, independence);
    }

    /** The designated UUID, or null to clear. */
    public static String heir(JsonElement value) {
        if (!value.isJsonObject() || value.getAsJsonObject().size() != 1 || !value.getAsJsonObject().has("heir"))
            throw new IllegalArgumentException("succession must be {\"heir\":\"citizen UUID\"} or {\"heir\":null}");
        return heirValue(value.getAsJsonObject().get("heir"));
    }

    private static String heirValue(JsonElement heir) {
        if (heir.isJsonNull()) return null;
        if (!heir.isJsonPrimitive() || !heir.getAsJsonPrimitive().isString() || !UUID.matcher(heir.getAsString()).matches())
            throw new IllegalArgumentException("succession heir must be a lowercase citizen UUID or null");
        return heir.getAsString();
    }

    private static Independence independence(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("succession.independence must be an object");
        JsonObject json = element.getAsJsonObject();
        for (String key : json.keySet())
            if (!Set.of("slot", "ruler", "citizens", "radius").contains(key))
                throw new IllegalArgumentException("succession.independence has unknown key " + key);
        String slot = string(json.get("slot"), "succession.independence.slot");
        if (!KING.matcher(slot).matches()) throw new IllegalArgumentException("succession.independence.slot must be a King id");
        String ruler = string(json.get("ruler"), "succession.independence.ruler");
        if (!UUID.matcher(ruler).matches()) throw new IllegalArgumentException("succession.independence.ruler must be a lowercase citizen UUID");
        List<String> citizens = json.has("citizens") ? uuids(json.get("citizens"), "succession.independence.citizens", MAX_SECEDING) : List.of();
        if (citizens.contains(ruler)) throw new IllegalArgumentException("succession.independence.citizens must not repeat the ruler");
        JsonElement radius = json.get("radius");
        if (radius == null || !radius.isJsonPrimitive() || !radius.getAsJsonPrimitive().isNumber()
            || radius.getAsDouble() != Math.rint(radius.getAsDouble())
            || radius.getAsInt() < MIN_INDEPENDENT_RADIUS || radius.getAsInt() > MAX_INDEPENDENT_RADIUS)
            throw new IllegalArgumentException("succession.independence.radius must be a whole number " + MIN_INDEPENDENT_RADIUS + "-" + MAX_INDEPENDENT_RADIUS);
        return new Independence(slot, ruler, citizens, radius.getAsInt());
    }

    private static String string(JsonElement element, String field) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException(field + " must be a string");
        return element.getAsString();
    }

    private static List<String> uuids(JsonElement element, String field, int max) {
        if (!element.isJsonArray()) throw new IllegalArgumentException(field + " must be an array of citizen UUIDs");
        JsonArray array = element.getAsJsonArray();
        if (array.size() > max) throw new IllegalArgumentException(field + " allows at most " + max + " entries");
        List<String> values = new ArrayList<>();
        for (JsonElement entry : array) {
            String uuid = string(entry, field);
            if (!UUID.matcher(uuid).matches()) throw new IllegalArgumentException(field + " entries must be lowercase citizen UUIDs");
            if (values.contains(uuid)) throw new IllegalArgumentException(field + " lists " + uuid + " twice");
            values.add(uuid);
        }
        return values;
    }
}
