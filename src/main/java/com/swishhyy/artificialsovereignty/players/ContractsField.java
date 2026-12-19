package com.swishhyy.artificialsovereignty.players;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** The "contracts" decision field: public delivery requests, employment, quests and bounties for players. */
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
            + " while your King lacks it. Completions are reported to you. Servers may disable contracts or cap how many are open."
            + " Optional \"kind\" (default deliver; other kinds take no deliver items, the player accepts first and the server"
            + " verifies the work): serve (target \"claim\" or x,y,z, amount minutes 1-120, radius 4-64: time present, e.g. a wage),"
            + " escort (target one of your citizen UUIDs, amount minutes, radius 4-32: time near that loaded citizen),"
            + " explore (target x,z, radius 4-64: reach the place once), bounty (target an entity type such as zombie, player:<name>"
            + " while you are hostile to them and the server allows player hostility, or king:<id> while you are at war and the server"
            + " allows warfare; amount kills 1-64), build (target one of your project IDs: complete when the project is complete and"
            + " the player spent a minute at the site). Serve, escort and bounty can be repeated by the same player.";
    }

    @Override public void validate(JsonElement value) {
        ContractOrders.parse(value);
    }
}
