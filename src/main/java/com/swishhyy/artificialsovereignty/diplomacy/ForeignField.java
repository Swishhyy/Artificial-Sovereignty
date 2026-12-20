package com.swishhyy.artificialsovereignty.diplomacy;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** The "foreign" decision field: typed treaty terms, sanctions and ambassadors. */
public final class ForeignField implements DecisionField {
    public static final String NAME = "foreign";

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"terms\":{\"<id of a treaty you propose in this decision>\":{\"type\":\"non_aggression|peace|defense|alliance|trade"
            + "|tribute|vassalage|territory|ultimatum\", ...}},\"sanction\":[\"king:<id>\",\"player:<name>\"],\"lift\":[...],"
            + "\"ambassadors\":{\"<king id>\":\"<your citizen UUID> or none\"}}. Optional machine-checked clauses travel with the proposal"
            + " and bind only once the treaty is active: pacific types (non_aggression, peace, defense, alliance, vassalage) make an"
            + " attack by one party's citizens on the other's, or a war declaration between them, a recorded violation;"
            + " defense/alliance/vassalage partners hear when the other is attacked (via ambassador or King presence in messenger mode);"
            + " tribute/vassalage/trade take payer (a party), items (1-4 IDs with counts) and everyDays 1-" + TreatyTerms.MAX_PERIOD_DAYS
            + " (trade also returnItems the other party owes): each period the obligation is paid only when a citizen of the payer runs"
            + " pay_tribute beside the recipient King with the items, else it is recorded as missed; territory takes maxRadius"
            + " {\"<party>\":" + TreatyTerms.MIN_RADIUS + "-" + TreatyTerms.MAX_RADIUS + "} claim caps; ultimatum takes deadlineDay"
            + " (before the proposal lapses) and onExpiry war|none, applied if the partner has not accepted by then (war only where the"
            + " server allows it). endsIf [\"violation\",\"tribute_missed\",\"war\"] makes the treaty end as broken by the culprit."
            + " Sanctions (the only embargo list) refuse offers, trade, deals and deliveries, contracts and petitions with that King"
            + " or player without declaring hostility. An ambassador standing beside the other"
            + " King lets you correspond in messenger mode without your King travelling.";
    }

    @Override public void validate(JsonElement value) {
        ForeignOrders.parse(value);
    }
}
