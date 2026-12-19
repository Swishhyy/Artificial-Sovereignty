package com.swishhyy.artificialsovereignty.diplomacy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import java.util.Set;
import java.util.TreeSet;

/**
 * One entry of {@code government.relationships}: either a bare stance ({@code "hostile"}) or
 * {@code {"stance":"hostile","reason":"..."}}. The reason is the King's own words, journaled with the change.
 */
public record StanceOrder(String stance, String reason) {
    public static final int MAX_REASON = 160;
    public static final String EXAMPLE = "{\"king:king_2\":\"peaceful\",\"player:Steve\":{\"stance\":\"wary\",\"reason\":\"took wheat from our farm\"}}";
    private static final Set<String> KEYS = Set.of("stance", "reason");

    public static StanceOrder parse(JsonElement value, String field) {
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) return new StanceOrder(stance(value.getAsString(), field), null);
        if (value == null || !value.isJsonObject())
            throw new IllegalArgumentException("Field '" + field + "' must be a stance or {\"stance\":...,\"reason\":...}; e.g. " + EXAMPLE);
        JsonObject order = value.getAsJsonObject();
        for (String key : order.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("Field '" + field + "' has unknown key " + key + "; allowed " + KEYS);
        JsonElement stance = order.get("stance");
        if (stance == null || !stance.isJsonPrimitive() || !stance.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Field '" + field + ".stance' must be one of " + new TreeSet<>(Government.STANCES));
        String reason = order.has("reason") ? KingdomIdentity.text(order.get("reason"), field + ".reason", MAX_REASON) : null;
        return new StanceOrder(stance(stance.getAsString(), field), reason);
    }

    private static String stance(String stance, String field) {
        if (!Government.STANCES.contains(stance))
            throw new IllegalArgumentException("Field '" + field + "': stance must be one of " + new TreeSet<>(Government.STANCES)
                + ", got '" + stance + "'; e.g. " + EXAMPLE);
        return stance;
    }
}
