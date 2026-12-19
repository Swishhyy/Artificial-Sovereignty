package com.swishhyy.artificialsovereignty.governance;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.llm.DecisionField;

/** Trials, bounties, appointments, factions, the prison and citizenship answers; also documents structured law. */
public final class CivicsField implements DecisionField {
    public static final String NAME = "civics";

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"verdicts\":{\"player:<uuid>|citizen:<uuid>\":{\"verdict\":\"guilty\",\"detainDays\":2,\"fineBread\":4,\"exileDays\":0,"
            + "\"restitutionItem\":\"oak_log\",\"restitutionCount\":8}},\"bounties\":{\"player:<uuid>\":{\"item\":\"emerald\",\"count\":3,\"days\":7}},"
            + "\"appointments\":{\"office\":\"citizen:<uuid>|player:<name or uuid>|\"\"\"},\"factions\":{\"name\":{\"leader\":\"uuid\","
            + "\"members\":[\"uuid\"],\"aim\":\"text\"}},\"prison\":{\"x\":0,\"y\":64,\"z\":0,\"radius\":3},\"applications\":{\"player:<uuid>\":\"accept|deny\"}}\n"
            + "  At most " + CivicOrders.MAX_ENTRIES + " entries per map; null removes a bounty, faction or the prison. Verdicts close a pending trial (players)"
            + " or judge one of your citizens; innocent carries no sentence. A detained citizen stops working and walks to the prison;"
            + " a detained player is asked to stay there (leaving is an \"escape\" event). Bounties are paid from your own inventory to the"
            + " player who kills the target, only if the server allows. Players accept an offered office with chat \"accept office <office>\".\n"
            + "  Structured law: government.enforcement.<law> also takes \"item\" (carrying/wearing), \"zone\" (a named place) and \"zoneRadius\"\n"
            + "  1-" + Government.MAX_ZONE_RADIUS + " (jurisdiction), \"exceptions\" " + Government.EXCEPTIONS + ", \"warnings\" 0-" + Government.MAX_WARNINGS
            + " (first offenses only warn), \"repeatAfter\" 2-" + Government.MAX_REPEAT_AFTER + " with \"repeatResponse\", \"also\" (up to "
            + Government.MAX_EXTRA_RESPONSES + " more responses), \"authority\" (an office), \"restitutionItem\"/\"restitutionCount\", \"exileDays\" 1-"
            + Government.MAX_EXILE_DAYS + ", \"detainDays\" 1-" + Government.MAX_DETAIN_DAYS + ".\n"
            + "  Events: " + Government.EVENTS + ". Responses: " + Government.RESPONSES + " (trial opens a case for your verdict).\n"
            + "  government.polity (all optional): form, ideology, religion, customs (text), citizenRights/playerRights (up to " + Polity.MAX_RIGHTS
            + " statements), membershipRules {maxOffenses, refuseWanted, feeItem, feeCount}, taxItem (member tax item instead of bread),"
            + " ownership {storage: public|crown|department:<id>}, authority {office: [" + String.join(",", Polity.POWERS) + "]},"
            + " curfew {fromHour, toHour} (0-23, clock hours), lawExpiry {law: days, 0 = never}. The server may disable events, responses and"
            + " disruptive mechanics.";
    }

    @Override public void validate(JsonElement value) {
        CivicOrders.parse(value);
    }
}
