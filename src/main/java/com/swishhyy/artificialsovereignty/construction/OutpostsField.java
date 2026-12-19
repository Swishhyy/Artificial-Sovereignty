package com.swishhyy.artificialsovereignty.construction;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The "outposts" decision field: found or abandon secondary claims such as camps, mines and second settlements. */
public final class OutpostsField implements DecisionField {
    public static final String NAME = "outposts";
    private static final Set<String> KEYS = Set.of("establish", "abandon");
    private static final Set<String> OUTPOST_KEYS = Set.of("x", "z", "radius", "purpose");

    public record Establish(int x, int z, int radius, String purpose) {}

    public record Orders(Map<String, Establish> establish, List<String> abandon) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"establish\":{\"iron_camp\":{\"x\":300,\"z\":-40,\"radius\":16,\"purpose\":\"iron mine\"}},\"abandon\":[\"old_camp\"]}\n"
            + "  A secondary square claim in your dimension where citizens may build and edit like in your main claim. A living citizen\n"
            + "  (or you) must stand loaded inside it when it is founded. It may not overlap other kingdoms' claims or protected areas.\n"
            + "  The server caps how many, their radius and distance from your centre (see your settlement section for current ones).";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static Orders parse(JsonElement value) {
        JsonObject orders = JsonRead.object(value, NAME);
        JsonRead.onlyKeys(orders, KEYS, NAME);
        List<String> abandon = new ArrayList<>();
        if (orders.has("abandon"))
            for (JsonElement name : JsonRead.array(orders.get("abandon"), NAME + ".abandon", ConstructionSettings.LIMIT_OUTPOSTS))
                abandon.add(JsonRead.matching(name, NAME + ".abandon", JsonRead.NAME));
        Map<String, Establish> establish = new LinkedHashMap<>();
        if (orders.has("establish")) {
            JsonObject outposts = JsonRead.object(orders.get("establish"), NAME + ".establish");
            if (outposts.size() > ConstructionSettings.LIMIT_OUTPOSTS)
                throw new IllegalArgumentException(NAME + ".establish allows at most " + ConstructionSettings.LIMIT_OUTPOSTS + " outposts");
            for (var entry : outposts.entrySet()) {
                String field = NAME + "." + entry.getKey();
                if (!JsonRead.NAME.matcher(entry.getKey()).matches()) throw new IllegalArgumentException("Invalid outpost name " + entry.getKey());
                JsonObject outpost = JsonRead.object(entry.getValue(), field);
                JsonRead.onlyKeys(outpost, OUTPOST_KEYS, field);
                establish.put(entry.getKey(), new Establish(
                    JsonRead.integer(outpost.get("x"), field + ".x", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL),
                    JsonRead.integer(outpost.get("z"), field + ".z", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL),
                    JsonRead.integer(outpost.get("radius"), field + ".radius", ConstructionSettings.MIN_OUTPOST_RADIUS,
                        ConstructionSettings.LIMIT_OUTPOST_RADIUS),
                    outpost.has("purpose") ? JsonRead.matching(outpost.get("purpose"), field + ".purpose", JsonRead.LABEL) : null));
            }
        }
        return new Orders(establish, abandon);
    }
}
