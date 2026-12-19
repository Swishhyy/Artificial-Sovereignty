package com.swishhyy.artificialsovereignty.economy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The "deals" decision field: propose, accept, reject or cancel binding exchanges with other Kings. */
public final class DealsField implements DecisionField {
    public static final String NAME = "deals";
    public static final int MAX_QUANTITY = 64;
    public static final int MAX_TIMES = 64;
    public static final int MAX_EVERY_DAYS = 30;
    static final int MAX_ORDERS = 8;
    private static final Set<String> KEYS = Set.of("propose", "accept", "reject", "cancel");
    private static final Set<String> TERM_KEYS = Set.of("to", "give", "quantity", "receive", "price", "times", "everyDays");
    private static final Pattern KING = Pattern.compile("[a-zA-Z0-9_-]{1,40}");
    /** "proposer:id", or a bare id for the deciding King's own proposal. */
    public static final Pattern REFERENCE = Pattern.compile("([a-zA-Z0-9_-]{1,40}:)?[a-z0-9_-]{1,32}");

    public record Proposal(String id, String to, String give, int quantity, String receive, int price, int times, int everyDays) {}

    public record Orders(List<Proposal> propose, List<String> accept, List<String> reject, List<String> cancel) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"propose\":{\"grain_for_iron\":{\"to\":\"king_id\",\"give\":\"minecraft:wheat\",\"quantity\":32,\"receive\":\"minecraft:iron_ingot\","
            + "\"price\":4,\"times\":3,\"everyDays\":7}},\n  \"accept\":[\"proposer:id\"],\"reject\":[\"proposer:id\"],\"cancel\":[\"id or proposer:id\"]}"
            + " (at most " + MAX_ORDERS + " per list). You give quantity of give, the other King gives price of receive; omit\n"
            + "  either side for tribute or a gift (item may be \"currency\"). times 1-" + MAX_TIMES + " deliveries, everyDays 0-" + MAX_EVERY_DAYS
            + " schedules one per period;\n  missed scheduled deliveries are shown to both Kings. Counter-offer by rejecting and proposing. Each delivery is a real\n"
            + "  exchange made by either side's citizen at the other King with deliver_to_king. Cancelling an accepted deal breaks it.";
    }

    @Override public void validate(JsonElement value) {
        parse(value);
    }

    public static Orders parse(JsonElement value) {
        JsonObject deals = JsonRead.object(value, NAME);
        JsonRead.onlyKeys(deals, KEYS, NAME);
        List<Proposal> proposals = new ArrayList<>();
        if (deals.has("propose")) {
            JsonObject propose = JsonRead.object(deals.get("propose"), NAME + ".propose");
            if (propose.size() > MAX_ORDERS) throw new IllegalArgumentException(NAME + ".propose allows at most " + MAX_ORDERS + " deals");
            for (var entry : propose.entrySet()) proposals.add(proposal(entry.getKey(), entry.getValue()));
        }
        return new Orders(proposals, references(deals, "accept"), references(deals, "reject"), references(deals, "cancel"));
    }

    private static Proposal proposal(String id, JsonElement value) {
        String field = NAME + ".propose." + id;
        if (!JsonRead.NAME.matcher(id).matches()) throw new IllegalArgumentException("Invalid deal id " + id + "; use " + JsonRead.NAME);
        JsonObject terms = JsonRead.object(value, field);
        JsonRead.onlyKeys(terms, TERM_KEYS, field);
        String give = terms.has("give") ? JsonRead.matching(terms.get("give"), field + ".give", EconomyField.ITEM) : null;
        String receive = terms.has("receive") ? JsonRead.matching(terms.get("receive"), field + ".receive", EconomyField.ITEM) : null;
        if (give == null && receive == null) throw new IllegalArgumentException(field + " needs give, receive or both");
        int quantity = give == null ? 0 : JsonRead.integer(terms.get("quantity"), field + ".quantity", 1, MAX_QUANTITY);
        int price = receive == null ? 0 : JsonRead.integer(terms.get("price"), field + ".price", 1, MAX_QUANTITY);
        int times = terms.has("times") ? JsonRead.integer(terms.get("times"), field + ".times", 1, MAX_TIMES) : 1;
        int everyDays = terms.has("everyDays") ? JsonRead.integer(terms.get("everyDays"), field + ".everyDays", 0, MAX_EVERY_DAYS) : 0;
        return new Proposal(id, JsonRead.matching(terms.get("to"), field + ".to", KING), give, quantity, receive, price, times, everyDays);
    }

    private static List<String> references(JsonObject deals, String key) {
        if (!deals.has(key)) return List.of();
        List<String> references = new ArrayList<>();
        for (JsonElement reference : JsonRead.array(deals.get(key), NAME + "." + key, MAX_ORDERS))
            references.add(JsonRead.matching(reference, NAME + "." + key + " entry", REFERENCE));
        return references;
    }

    /** Splits "proposer:id" (or a bare id meaning {@code self}) into proposer and id. */
    public static Map.Entry<String, String> split(String reference, String self) {
        int colon = reference.indexOf(':');
        return colon < 0 ? Map.entry(self, reference) : Map.entry(reference.substring(0, colon), reference.substring(colon + 1));
    }
}
