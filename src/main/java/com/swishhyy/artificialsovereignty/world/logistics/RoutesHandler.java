package com.swishhyy.artificialsovereignty.world.logistics;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.logistics.RoutesField;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.PlacesField;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Applies "routes": every stop must be a named place now or one named in the same decision. */
public final class RoutesHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        var kingdom = context.kingdom();
        Map<String, List<String>> orders = RoutesField.parse(value);
        Set<String> places = new HashSet<>(GeographyMemory.of(kingdom).places().keySet());
        var named = context.field(PlacesField.NAME);
        if (named != null && named.isJsonObject())
            named.getAsJsonObject().entrySet().forEach(place -> {
                if (PlacesField.isForget(place.getValue())) places.remove(place.getKey());
                else places.add(place.getKey());
            });
        Set<String> names = new HashSet<>(kingdom.economy().routes.keySet());
        for (var entry : orders.entrySet()) {
            if (entry.getValue() == null) {
                if (!names.remove(entry.getKey())) throw new IllegalArgumentException("Cannot forget unknown route " + entry.getKey());
                continue;
            }
            for (String stop : entry.getValue())
                if (!places.contains(stop)) throw new IllegalArgumentException("Route " + entry.getKey() + ": unknown place " + stop + " (name it in places first)");
            names.add(entry.getKey());
        }
        if (names.size() > EconomyRecords.MAX_ROUTES)
            throw new IllegalArgumentException("At most " + EconomyRecords.MAX_ROUTES + " routes; forget some first");
        return () -> orders.forEach((name, stops) -> {
            if (stops == null) kingdom.economy().routes.remove(name);
            else kingdom.economy().routes.put(name, stops);
        });
    }
}
