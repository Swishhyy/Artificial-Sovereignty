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
            + "\"citizenNaming\":\"<=" + KingdomIdentity.MAX_CITIZEN_NAMING + " chars\",\"banner\":{\"base\":\"white\",\"layers\":[{\"pattern\":\"stripe_center\",\"color\":\"red\"}]},"
            + "\"districts\":{\"market\":{\"name\":\"Market Ward\",\"x\":0,\"z\":0,\"radius\":24}},"
            + "\"customs\":[\"<=" + KingdomIdentity.MAX_CUSTOM + " chars\"]}. Replaces your whole identity;"
            + " name and colors are required, the rest optional (at most " + KingdomIdentity.MAX_SETTLEMENTS + " settlement names, "
            + KingdomIdentity.MAX_DISTRICTS + " districts in your home dimension, " + KingdomIdentity.MAX_CUSTOMS + " customs or traits of your rule and people, " + BannerDesign.MAX_LAYERS + " banner layers using vanilla loom\n"
            + "  pattern names and dye colors). Name tags show the name; clothing uses the colors; players entering your claim see the\n"
            + "  name and the district or settlement (a named place within " + SettlementLabels.SETTLEMENT_RADIUS + " blocks). The banner is only a design:\n"
            + "  loom_banner and place_banner make and raise real ones. Players see the name, banner and customs on your kingdom screen.\n"
            + "  It outlasts any one sovereign. Purely cosmetic and record-keeping.";
    }

    @Override public void validate(JsonElement value) {
        KingdomIdentity.parse(value);
    }
}
