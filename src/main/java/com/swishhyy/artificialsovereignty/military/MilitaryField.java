package com.swishhyy.artificialsovereignty.military;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** Optional squads, platoons, formal wars, accords and prisoners. */
public final class MilitaryField implements DecisionField {
    public static final String NAME = "military";

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"squads\":{\"name\":{\"members\":[\"UUID\"],\"leader\":\"UUID\",\"rally\":{\"x\":0,\"y\":64,\"z\":0},"
            + "\"objective\":{\"text\":\"...\",\"place\":\"name\",\"king\":\"king_id\"},\"formation\":{\"shape\":\"line\",\"spacing\":2}}},\n"
            + "  \"platoons\":{\"name\":{\"squads\":[\"squad\"],\"officer\":\"UUID\"}},\n"
            + "  \"war\":{\"declare\":[\"king_id\"],\"peace\":[\"king_id\"],\"surrender\":[\"king_id\"],\"aims\":{\"king_id\":\"text\"}},\n"
            + "  \"accords\":{\"propose\":[{\"id\":\"a1\",\"with\":\"king_id\",\"terms\":\"text\",\"peace\":true,"
            + "\"cede\":{\"by\":\"proposer|partner\",\"x\":0,\"z\":0,\"radius\":8},\"merge\":\"proposer|partner\"}],\n"
            + "  \"accept\":[\"proposer_king:id\"],\"reject\":[\"proposer_king:id\"],\"withdraw\":[\"id\"]},\"prisoners\":{\"release\":[\"UUID\"]}}\n"
            + "  All optional. \"squads\"/\"platoons\" replace all ({} disbands; at most " + MilitaryOrders.MAX_SQUADS + " squads of "
            + MilitaryOrders.MAX_MEMBERS + ", " + MilitaryOrders.MAX_PLATOONS + " platoons); a citizen is in one squad, a squad in one platoon.\n"
            + "  Objectives are shown to you and tested by templates with check_condition condition=objective (place/king);\n"
            + "  formation shapes line|column|wedge|circle (spacing 1-6) place followers for follow_leader and hold_formation.\n"
            + "  Squads grant no powers. Declaring war (server must allow it) sets you hostile, is recorded in both histories and\n"
            + "  delivered; aims are shown to both sides. Peace is unilateral: ends your declaration and hostility. Surrender ends\n"
            + "  your side of a war and is announced as surrender. Accords bind only when the other King accepts: peace ends both\n"
            + "  declarations and frees prisoners taken from each other; cede moves a square (half-width " + MilitaryOrders.MIN_CESSION_RADIUS
            + "-" + MilitaryOrders.MAX_CESSION_RADIUS + ") that lies wholly\n"
            + "  inside the ceder's claim (not its center); merge folds that party's kingdom into the other, its King becoming a\n"
            + "  citizen. Cession and merger need server permission. Terms are free text both Kings read; nothing enforces them.";
    }

    @Override public void validate(JsonElement value) {
        MilitaryOrders.parse(value);
    }
}
