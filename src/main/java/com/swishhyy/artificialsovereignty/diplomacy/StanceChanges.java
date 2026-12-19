package com.swishhyy.artificialsovereignty.diplomacy;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Records each relationship a King's decision changed, with the King's stated reason, in the kingdom's
 * stance history and journal. Only facts are kept; nothing here scores or suggests a stance.
 */
public final class StanceChanges {
    public static final String DEFAULT_STANCE = "neutral";
    public static final String JOURNAL_CATEGORY = "stance";

    private StanceChanges() {}

    /** Compares the relationships before and after a decision; {@code journal} receives (category, text). */
    public static void record(Map<String, String> before, Map<String, String> after, JsonObject decision, long day,
                              ForeignAffairs foreign, BiConsumer<String, String> journal) {
        JsonObject orders = relationships(decision);
        after.forEach((subject, stance) -> {
            String old = before.getOrDefault(subject, DEFAULT_STANCE);
            if (Objects.equals(old, stance)) return;
            String reason = orders != null && orders.has(subject) ? StanceOrder.parse(orders.get(subject), subject).reason() : null;
            String text = subject + " " + old + " -> " + stance + (reason == null ? "" : " (" + reason + ")");
            foreign.stance(day, text);
            journal.accept(JOURNAL_CATEGORY, text);
        });
    }

    private static JsonObject relationships(JsonObject decision) {
        if (decision == null || !decision.has("government") || !decision.get("government").isJsonObject()) return null;
        JsonObject government = decision.getAsJsonObject("government");
        return government.has("relationships") && government.get("relationships").isJsonObject() ? government.getAsJsonObject("relationships") : null;
    }
}
