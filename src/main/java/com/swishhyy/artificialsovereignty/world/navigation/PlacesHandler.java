package com.swishhyy.artificialsovereignty.world.navigation;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.Place;
import com.swishhyy.artificialsovereignty.navigation.PlacesField;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Applies the King's "places" field after checking the result fits the memory's place cap. */
public final class PlacesHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        var kingdom = context.kingdom();
        Set<String> names = new HashSet<>(kingdom.geography == null ? Set.of() : GeographyMemory.of(kingdom).places().keySet());
        Map<String, Place> named = new LinkedHashMap<>();
        for (var entry : value.getAsJsonObject().entrySet()) {
            String name = entry.getKey();
            if (PlacesField.isForget(entry.getValue())) {
                if (!names.remove(name)) throw new IllegalArgumentException("Cannot forget unknown place " + name);
                continue;
            }
            JsonObject fields = entry.getValue().getAsJsonObject();
            String dimension = fields.has("dimension") ? fields.get("dimension").getAsString() : context.kingdom().kingDimension;
            String note = fields.has("note") ? fields.get("note").getAsString() : "";
            named.put(name, new Place(fields.get("x").getAsInt(), fields.get("y").getAsInt(), fields.get("z").getAsInt(),
                dimension, note, context.day()));
            names.add(name);
        }
        if (names.size() > GeographyMemory.MAX_PLACES)
            throw new IllegalArgumentException("At most " + GeographyMemory.MAX_PLACES + " places; forget some first");
        Set<String> kept = Set.copyOf(names);
        return () -> {
            GeographyMemory memory = GeographyMemory.of(kingdom);
            memory.places().keySet().stream().filter(name -> !kept.contains(name)).toList().forEach(memory::forget);
            named.forEach(memory::name);
        };
    }
}
