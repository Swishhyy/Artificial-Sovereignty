package com.swishhyy.artificialsovereignty.players;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** The "contracts" decision field: public delivery requests players complete in person. */
public final class ContractsField implements DecisionField {
    public static final String NAME = "contracts";

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"post\":[{\"id\":\"wool_1\",\"description\":\"<=" + ContractOrders.MAX_DESCRIPTION + " chars\","
            + "\"deliver\":{\"white_wool\":16},\"reward\":{\"bread\":8},\"expiresDay\":40,\"maxCompletions\":3}],\"withdraw\":[\"old_id\"]}"
            + " (at most " + ContractOrders.MAX_ORDERS + " per list, " + ContractOrders.MAX_ITEM_KINDS + " item kinds per side,"
            + " expiresDay and maxCompletions optional). Posting an existing id replaces it. A player completes a contract in person"
            + " near your King; the reward comes from your King's own inventory at that moment, so the contract cannot be completed"
            + " while your King lacks it. Completions are reported to you. Servers may disable contracts or cap how many are open.";
    }

    @Override public void validate(JsonElement value) {
        ContractOrders.parse(value);
    }
}
