package com.swishhyy.artificialsovereignty.governance;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

public final class JusticeField implements DecisionField {
    @Override public String name() {
        return "justice";
    }

    @Override public String reference() {
        return "{\"pardon\":[\"player name or UUID\"],\"clear\":[\"player name or UUID\"]} (at most "
            + JusticeOrders.MAX_SUBJECTS + " each). pardon lifts wanted status, fines, restitution, exile, arrest and detention; clear erases the criminal record."
            + " Reputation facts are never erased. Law enforcement may also respond with \"fine\" plus \"fineBread\":1-"
            + Government.MAX_FINE_BREAD + " (a demand: the player pays voluntarily with chat \"pay fine\" near you unless the"
            + " server allows a nearby King to collect it) or \"wanted\" plus \"wantedDays\":1-" + Government.MAX_WANTED_DAYS
            + " (a record; it grants no right to attack, but makes the player arrestable where the server allows arrests). Optional \"severity\":1-" + Government.MAX_SEVERITY
            + " is recorded with each offense. Relationships accept \"player:<uuid>\" as well as \"player:Name\".";
    }

    @Override public void validate(JsonElement value) {
        JusticeOrders.parse(value);
    }
}
