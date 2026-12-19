package com.swishhyy.artificialsovereignty.military;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** Optional squads and formal war declarations. */
public final class MilitaryField implements DecisionField {
    public static final String NAME = "military";

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"squads\":{\"name\":{\"members\":[\"UUID\"],\"leader\":\"UUID\",\"rally\":{\"x\":0,\"y\":64,\"z\":0}}},"
            + "\"war\":{\"declare\":[\"king_id\"],\"peace\":[\"king_id\"]}}\n"
            + "  Optional. \"squads\" replaces every squad ({} disbands all; at most " + MilitaryOrders.MAX_SQUADS + " squads of "
            + MilitaryOrders.MAX_MEMBERS + "); a citizen is in at most one squad; leader must be a member; the rally point is in your\n"
            + "  kingdom's home (claim) dimension. Squads only feed rally and follow_leader; they grant no powers. Declaring war sets your\n"
            + "  stance toward that King to hostile, is recorded in both kingdoms' history and delivered to them as correspondence;\n"
            + "  it needs inter-king war allowed by the server; re-declaring only re-asserts hostility. Peace is unilateral: it ends\n"
            + "  your declaration, resets a hostile stance toward that King to neutral and tells them.";
    }

    @Override public void validate(JsonElement value) {
        MilitaryOrders.parse(value);
    }
}
