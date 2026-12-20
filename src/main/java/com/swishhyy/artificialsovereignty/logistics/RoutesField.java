package com.swishhyy.artificialsovereignty.logistics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The "routes" decision field: named transport routes through the kingdom's named places. */
public final class RoutesField implements DecisionField {
    public static final String NAME = "routes";
    public static final int MIN_STOPS = 2;
    public static final int MAX_STOPS = 16;

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"north_road\":[\"farm\",\"bridge\",\"town\"],\"old\":\"\"} names a route through " + MIN_STOPS + "-" + MAX_STOPS
            + " of your named places\n  (at most " + EconomyRecords.MAX_ROUTES + " routes; legs up to 512 blocks through loaded chunks). Used by follow_route and\n"
            + "  by haul/deliver_request route=<name> to carry loads between distant storages. \"\" forgets a route.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    /** Route name to its stops; a null value forgets the route. */
    public static Map<String, List<String>> parse(JsonElement value) {
        JsonObject routes = JsonRead.object(value, NAME);
        if (routes.size() > EconomyRecords.MAX_ROUTES)
            throw new IllegalArgumentException(NAME + " allows at most " + EconomyRecords.MAX_ROUTES + " entries");
        Map<String, List<String>> parsed = new LinkedHashMap<>();
        for (var entry : routes.entrySet()) {
            String name = entry.getKey();
            if (!JsonRead.NAME.matcher(name).matches()) throw new IllegalArgumentException("Invalid route name " + name + "; use " + JsonRead.NAME);
            if (JsonRead.isString(entry.getValue()) && entry.getValue().getAsString().isEmpty()) {
                parsed.put(name, null);
                continue;
            }
            var stops = JsonRead.array(entry.getValue(), NAME + "." + name, MAX_STOPS);
            if (stops.size() < MIN_STOPS) throw new IllegalArgumentException(NAME + "." + name + " needs at least " + MIN_STOPS + " places");
            List<String> names = new ArrayList<>();
            for (JsonElement stop : stops) names.add(JsonRead.matching(stop, NAME + "." + name + " stop", JsonRead.NAME));
            parsed.put(name, List.copyOf(names));
        }
        return parsed;
    }
}
