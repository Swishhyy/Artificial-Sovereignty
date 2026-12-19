package com.swishhyy.artificialsovereignty.navigation;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * The "share_geography" decision field: tell another King about features this kingdom saw itself.
 * The King only chooses which kinds and how many; positions always come from its own memory.
 */
public final class ShareGeographyField implements DecisionField {
    public static final String NAME = "share_geography";
    public static final int MAX_FEATURES = 32;
    private static final int DEFAULT_FEATURES = 16;
    private static final String KING_PATTERN = "[A-Za-z0-9_-]{1,32}";
    private static final Set<String> KEYS = Set.of("king", "kinds", "limit");

    /** A validated share order. */
    public record Order(String king, Set<FeatureKind> kinds, int limit) {}

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String reference() {
        return "{\"king\":\"other_id\",\"kinds\":[\"ore\",\"water\"],\"limit\":16} tells that King up to " + MAX_FEATURES
            + " features of those kinds\n  your own citizens saw (freshest first; never ones reported to you). Kinds: "
            + String.join(", ", java.util.Arrays.stream(FeatureKind.values()).map(FeatureKind::label).toList())
            + ". Messenger mode needs your King beside theirs.";
    }

    @Override
    public void validate(JsonElement value) {
        parse(value);
    }

    public static Order parse(JsonElement value) {
        if (!value.isJsonObject()) throw new IllegalArgumentException("share_geography must be {king, kinds, limit}");
        JsonObject order = value.getAsJsonObject();
        for (String key : order.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown key " + key + " in share_geography");
        JsonElement king = order.get("king");
        if (king == null || !king.isJsonPrimitive() || !king.getAsString().matches(KING_PATTERN))
            throw new IllegalArgumentException("share_geography needs the receiving king's id");
        JsonElement kinds = order.get("kinds");
        if (kinds == null || !kinds.isJsonArray() || kinds.getAsJsonArray().isEmpty())
            throw new IllegalArgumentException("share_geography needs kinds, e.g. [\"ore\",\"forest\"]");
        Set<FeatureKind> chosen = EnumSet.noneOf(FeatureKind.class);
        for (JsonElement kind : kinds.getAsJsonArray()) {
            if (!kind.isJsonPrimitive()) throw new IllegalArgumentException("share_geography kinds must be names");
            try {
                chosen.add(FeatureKind.valueOf(kind.getAsString().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException unknown) {
                throw new IllegalArgumentException("Unknown feature kind " + kind.getAsString());
            }
        }
        int limit = DEFAULT_FEATURES;
        if (order.has("limit")) {
            JsonElement count = order.get("limit");
            if (!count.isJsonPrimitive() || !count.getAsJsonPrimitive().isNumber() || count.getAsDouble() != Math.rint(count.getAsDouble())
                || count.getAsInt() < 1 || count.getAsInt() > MAX_FEATURES)
                throw new IllegalArgumentException("share_geography limit must be 1-" + MAX_FEATURES);
            limit = count.getAsInt();
        }
        return new Order(king.getAsString(), Set.copyOf(chosen), limit);
    }
}
