package com.swishhyy.artificialsovereignty.simulation;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** The "offlineRecruits" decision field: a standing order for recruitments queued while the kingdom is unloaded. */
public final class OfflineRecruitsField implements DecisionField {
    public static final String NAME = "offlineRecruits";
    public static final int MAX_ORDER = 8;

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "0-" + MAX_ORDER + ": while no player keeps your kingdom loaded, queue up to this many recruitments, at most one per game day,"
            + " each only if your last loaded survey showed a free valid bed and enough bread in your own inventory."
            + " Each is confirmed when you load again (real bed found, real bread taken from you) or rolled back; 0 cancels."
            + " Only works when the server enables unloadedSimulation.offlineRecruitment.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static int parse(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(NAME + " must be a whole number 0-" + MAX_ORDER);
        double number = value.getAsDouble();
        if (number != Math.rint(number) || number < 0 || number > MAX_ORDER)
            throw new IllegalArgumentException(NAME + " must be a whole number 0-" + MAX_ORDER + ", got " + value);
        return (int) number;
    }
}
