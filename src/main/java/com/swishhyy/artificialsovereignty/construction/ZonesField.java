package com.swishhyy.artificialsovereignty.construction;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The "zones" decision field: the King's settlement plan of named rectangles (districts, lots, roads, no-build areas). */
public final class ZonesField implements DecisionField {
    public static final String NAME = "zones";
    private static final Set<String> KEYS = Set.of("set", "remove");
    private static final Set<String> ZONE_KEYS = Set.of("kind", "x1", "z1", "x2", "z2", "purpose");

    public record Orders(Map<String, Zone> set, List<String> remove) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"set\":{\"market\":{\"kind\":\"lot\",\"x1\":0,\"z1\":0,\"x2\":15,\"z2\":10,\"purpose\":\"market\"}},\"remove\":[\"old\"]}\n"
            + "  Your settlement plan: kinds " + Zone.KINDS + ". Projects never enter no_build zones; only path projects enter\n"
            + "  road zones; a project naming \"zone\" must fit inside that district or lot. At most " + ConstructionRecords.MAX_ZONES
            + " zones, sides up to " + Zone.MAX_SIDE + ", corners inside your claim or outposts.\n"
            + "  Zones apply to project orders from the next decision; existing projects are not re-checked when zones change.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static Orders parse(JsonElement value) {
        JsonObject orders = JsonRead.object(value, NAME);
        JsonRead.onlyKeys(orders, KEYS, NAME);
        List<String> remove = new ArrayList<>();
        if (orders.has("remove"))
            for (JsonElement name : JsonRead.array(orders.get("remove"), NAME + ".remove", ConstructionRecords.MAX_ZONES))
                remove.add(JsonRead.matching(name, NAME + ".remove", JsonRead.NAME));
        Map<String, Zone> set = new LinkedHashMap<>();
        if (orders.has("set")) {
            JsonObject zones = JsonRead.object(orders.get("set"), NAME + ".set");
            if (zones.size() > ConstructionRecords.MAX_ZONES)
                throw new IllegalArgumentException(NAME + ".set allows at most " + ConstructionRecords.MAX_ZONES + " zones");
            for (var entry : zones.entrySet()) {
                String field = NAME + "." + entry.getKey();
                if (!JsonRead.NAME.matcher(entry.getKey()).matches()) throw new IllegalArgumentException("Invalid zone name " + entry.getKey());
                JsonObject zone = JsonRead.object(entry.getValue(), field);
                JsonRead.onlyKeys(zone, ZONE_KEYS, field);
                String kind = JsonRead.matching(zone.get("kind"), field + ".kind", JsonRead.NAME);
                String purpose = zone.has("purpose") ? JsonRead.matching(zone.get("purpose"), field + ".purpose", JsonRead.LABEL) : null;
                try {
                    set.put(entry.getKey(), Zone.between(kind,
                        JsonRead.integer(zone.get("x1"), field + ".x1", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL),
                        JsonRead.integer(zone.get("z1"), field + ".z1", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL),
                        JsonRead.integer(zone.get("x2"), field + ".x2", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL),
                        JsonRead.integer(zone.get("z2"), field + ".z2", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL), purpose));
                } catch (IllegalArgumentException invalid) {
                    throw new IllegalArgumentException(field + ": " + invalid.getMessage());
                }
            }
        }
        return new Orders(set, remove);
    }
}
