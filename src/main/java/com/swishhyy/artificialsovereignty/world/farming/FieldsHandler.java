package com.swishhyy.artificialsovereignty.world.farming;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.farming.FarmField;
import com.swishhyy.artificialsovereignty.farming.FarmingRecord;
import com.swishhyy.artificialsovereignty.farming.FieldsField;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Applies the King's "fields" decision; a field redrawn over the same ground keeps its survey history. */
public final class FieldsHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        var kingdom = context.kingdom();
        Map<String, FarmField> current = kingdom.farming == null ? Map.of() : kingdom.farming().fields();
        Set<String> names = new HashSet<>(current.keySet());
        Map<String, FarmField> named = new LinkedHashMap<>();
        Set<String> forgotten = new HashSet<>();
        for (var entry : value.getAsJsonObject().entrySet()) {
            String name = entry.getKey();
            if (FieldsField.isForget(entry.getValue())) {
                if (!names.remove(name)) throw new IllegalArgumentException("Cannot forget unknown field " + name);
                forgotten.add(name);
                continue;
            }
            FarmField field = FieldsField.parse(name, entry.getValue(), kingdom.kingDimension);
            FarmField previous = current.get(name);
            if (field.sameGround(previous)) field.keepSurvey(previous);
            named.put(name, field);
            names.add(name);
        }
        if (names.size() > FarmingRecord.MAX_FIELDS)
            throw new IllegalArgumentException("At most " + FarmingRecord.MAX_FIELDS + " fields; forget some first");
        return () -> {
            Map<String, FarmField> fields = kingdom.farming().fields();
            forgotten.forEach(fields::remove);
            fields.putAll(named);
        };
    }
}
