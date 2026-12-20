package com.swishhyy.artificialsovereignty.library;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** The "adopt" decision field: copy a ready-made library job or building into the kingdom, by name. */
public final class AdoptField implements DecisionField {
    public static final String NAME = "adopt";

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"farmer\":{\"storage\":\"granary\"},\"small_house\":{\"as\":\"stone_house\",\"wall\":\"cobblestone\"}} copies"
            + " ready-made library jobs or buildings (listed under \"starter library\") into your own templates and blueprints,"
            + " with your values for the parameters each lists; \"as\" renames the copy. Optional: you may design everything yourself."
            + " Storage values must name a registered storage (or one registered in the same decision). Assign or build them as usual.";
    }

    @Override public void validate(JsonElement value) {
        Adoption.parse(value, StarterLibrary.active());
    }
}
