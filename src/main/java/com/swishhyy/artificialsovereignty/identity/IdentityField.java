package com.swishhyy.artificialsovereignty.identity;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** The "identity" decision field: the kingdom's name, colors and naming notes. */
public final class IdentityField implements DecisionField {
    public static final String NAME = "identity";

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"name\":\"<=" + KingdomIdentity.MAX_NAME + " chars\",\"colors\":{\"primary\":\"#RRGGBB\",\"secondary\":\"#RRGGBB\"},"
            + "\"emblem\":\"<=" + KingdomIdentity.MAX_EMBLEM + " chars\",\"settlementNames\":{\"place_id\":\"name\"},"
            + "\"citizenNaming\":\"<=" + KingdomIdentity.MAX_CITIZEN_NAMING + " chars\"}. Replaces your whole identity;"
            + " name and colors are required, the rest optional (at most " + KingdomIdentity.MAX_SETTLEMENTS + " settlement names)."
            + " Name tags show the name; clothing uses the colors. Purely cosmetic and record-keeping.";
    }

    @Override public void validate(JsonElement value) {
        KingdomIdentity.parse(value);
    }
}
