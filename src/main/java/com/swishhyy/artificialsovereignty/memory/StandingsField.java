package com.swishhyy.artificialsovereignty.memory;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** The "standings" decision field: the King's own permanent record of friends, enemies and debts. */
public final class StandingsField implements DecisionField {
    public static final String NAME = "standings";

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"Dylan\":{\"status\":\"enemy\",\"note\":\"stole 4 diamonds day 3\",\"owesUs\":{\"diamond\":4}},"
            + "\"kingdom:king_2\":{\"status\":\"trade_partner\",\"weOwe\":{\"bread\":10}}} keeps your own permanent record of"
            + " players you have met and other kingdoms. status: " + new java.util.TreeSet<>(Standings.STATUSES)
            + " or forget (deletes the entry). Omitted fields keep their value; debts replace the old list. Up to "
            + Standings.MAX_ENTRIES + " entries, shown to you every review.";
    }

    @Override public void validate(JsonElement value) {
        Standings.parse(value);
    }
}
