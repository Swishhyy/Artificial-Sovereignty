package com.swishhyy.artificialsovereignty.memory;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** The "recall" decision field: search the kingdom's own remembered and journaled events. */
public final class RecallField implements DecisionField {
    public static final String NAME = "recall";

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"query\":\"words\",\"category\":\"citizen_death\",\"fromDay\":3,\"toDay\":9,\"limit\":" + RecallQuery.DEFAULT_LIMIT + "}"
            + " searches your kingdom's past events (every word must appear; \"\" matches all; category and days optional;"
            + " limit 1-" + RecallQuery.MAX_LIMIT + "). Matches, newest last, arrive as \"recalled events\" in your next review."
            + " Your whole history is searched: recent days in detail, older days as daily summaries.";
    }

    @Override public void validate(JsonElement value) {
        RecallQuery.parse(value);
    }
}
