package com.swishhyy.artificialsovereignty.economy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A kingdom's completed exchanges: recent trades, per-partner imports/exports and acceptances of its offers. */
public final class TradeBook {
    public static final int MAX_RECENT = 12;
    public static final int MAX_PARTNERS = 16;
    static final int MAX_ITEMS = 16;
    static final int MAX_OFFERS = 32;

    /** Totals received from and sent to one partner. */
    public static final class Flows {
        public Map<String, Integer> imports = new TreeMap<>();
        public Map<String, Integer> exports = new TreeMap<>();
    }

    public List<String> recent = new ArrayList<>();
    public Map<String, Flows> partners = new LinkedHashMap<>();
    public Map<String, Integer> offerAccepts = new TreeMap<>();

    /** Records one exchange from this kingdom's side; a null item or zero count means nothing moved that way. */
    public void record(long day, String partner, String sentItem, int sent, String receivedItem, int received, String label) {
        recent.add("day " + day + " " + label + " with " + partner + ": sent " + describe(sentItem, sent)
            + ", received " + describe(receivedItem, received));
        while (recent.size() > MAX_RECENT) recent.removeFirst();
        if (!partners.containsKey(partner) && partners.size() >= MAX_PARTNERS) partners.remove(partners.keySet().iterator().next());
        Flows flows = partners.computeIfAbsent(partner, ignored -> new Flows());
        add(flows.exports, sentItem, sent);
        add(flows.imports, receivedItem, received);
    }

    public void offerAccepted(String offer) {
        if (offerAccepts.containsKey(offer) || offerAccepts.size() < MAX_OFFERS) offerAccepts.merge(offer, 1, Integer::sum);
    }

    public String summary() {
        if (recent.isEmpty() && partners.isEmpty()) return "";
        StringBuilder text = new StringBuilder();
        partners.forEach((partner, flows) -> text.append(text.isEmpty() ? "" : "; ").append(partner)
            .append(" imports ").append(flows.imports).append(" exports ").append(flows.exports));
        if (!offerAccepts.isEmpty()) text.append("; your offers accepted ").append(offerAccepts);
        if (!recent.isEmpty()) text.append("; recent: ").append(String.join(" | ", recent));
        return text.toString();
    }

    private static void add(Map<String, Integer> totals, String item, int count) {
        if (item == null || count <= 0) return;
        if (totals.containsKey(item) || totals.size() < MAX_ITEMS) totals.merge(item, count, Integer::sum);
    }

    private static String describe(String item, int count) {
        return item == null || count <= 0 ? "nothing" : count + " " + item;
    }
}
