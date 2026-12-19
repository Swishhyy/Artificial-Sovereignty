package com.swishhyy.artificialsovereignty.diplomacy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.players.JsonFields;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Optional machine-readable clauses attached to a treaty. The server checks them while the treaty
 * is active: pacific types make attacks and war declarations between the parties violations,
 * tribute/vassalage/trade create delivery obligations per period, territory caps claim radii,
 * an ultimatum has a deadline, and endsIf makes the treaty end itself when a listed event happens.
 * Free-text terms stay the authoritative statement of what the Kings meant.
 */
public record TreatyTerms(String type, String payer, Map<String, Integer> items, Map<String, Integer> returnItems,
                          Integer everyDays, Map<String, Integer> maxRadius, Long deadlineDay, String onExpiry, List<String> endsIf) {
    public static final Set<String> TYPES = Set.of("non_aggression", "peace", "defense", "alliance", "trade", "tribute",
        "vassalage", "territory", "ultimatum");
    public static final Set<String> END_EVENTS = Set.of("violation", "tribute_missed", "war");
    public static final int MAX_PERIOD_DAYS = 30;
    public static final int MIN_RADIUS = 8;
    public static final int MAX_RADIUS = 256;
    private static final Set<String> KEYS = Set.of("type", "payer", "items", "returnItems", "everyDays", "maxRadius",
        "deadlineDay", "onExpiry", "endsIf");

    /** One party's recurring delivery to the other. */
    public record Obligation(String payer, String recipient, Map<String, Integer> items) {}

    /**
     * Parses terms for a treaty between proposer and partner. {@code day} is today and
     * {@code proposalDays} how long an unanswered proposal stays open, which bounds an ultimatum's deadline.
     */
    public static TreatyTerms parse(JsonElement element, String where, String proposer, String partner, long day, int proposalDays) {
        JsonObject fields = JsonFields.object(element, where);
        JsonFields.onlyKeys(fields, KEYS, where);
        String type = JsonFields.text(fields.get("type"), where + ".type", 32).toLowerCase(Locale.ROOT);
        if (!TYPES.contains(type)) throw new IllegalArgumentException(where + ".type must be one of " + TYPES);
        boolean delivers = type.equals("tribute") || type.equals("vassalage") || type.equals("trade");
        String payer = null;
        Map<String, Integer> items = null, returnItems = null;
        Integer everyDays = null;
        if (delivers) {
            payer = JsonFields.text(fields.get("payer"), where + ".payer", 64);
            if (!payer.equals(proposer) && !payer.equals(partner))
                throw new IllegalArgumentException(where + ".payer must be " + proposer + " or " + partner);
            items = JsonFields.items(fields.get("items"), where + ".items");
            everyDays = JsonFields.integer(fields.get("everyDays"), where + ".everyDays", 1, MAX_PERIOD_DAYS);
            if (type.equals("trade")) returnItems = JsonFields.items(fields.get("returnItems"), where + ".returnItems");
        }
        forbidUnless(fields, "payer", delivers, where, type);
        forbidUnless(fields, "items", delivers, where, type);
        forbidUnless(fields, "everyDays", delivers, where, type);
        forbidUnless(fields, "returnItems", type.equals("trade"), where, type);
        forbidUnless(fields, "maxRadius", type.equals("territory"), where, type);
        forbidUnless(fields, "deadlineDay", type.equals("ultimatum"), where, type);
        forbidUnless(fields, "onExpiry", type.equals("ultimatum"), where, type);
        Map<String, Integer> radius = null;
        if (type.equals("territory")) {
            JsonObject caps = JsonFields.object(fields.get("maxRadius"), where + ".maxRadius");
            if (caps.isEmpty()) throw new IllegalArgumentException(where + ".maxRadius needs " + proposer + " and/or " + partner);
            radius = new LinkedHashMap<>();
            for (var cap : caps.entrySet()) {
                if (!cap.getKey().equals(proposer) && !cap.getKey().equals(partner))
                    throw new IllegalArgumentException(where + ".maxRadius keys must be " + proposer + " or " + partner);
                radius.put(cap.getKey(), JsonFields.integer(cap.getValue(), where + ".maxRadius." + cap.getKey(), MIN_RADIUS, MAX_RADIUS));
            }
        }
        Long deadline = null;
        String onExpiry = null;
        if (type.equals("ultimatum")) {
            deadline = (long) JsonFields.integer(fields.get("deadlineDay"), where + ".deadlineDay", 0, Integer.MAX_VALUE);
            if (deadline <= day || deadline > day + proposalDays)
                throw new IllegalArgumentException(where + ".deadlineDay must be after day " + day + " and at most day " + (day + proposalDays));
            onExpiry = fields.has("onExpiry") ? JsonFields.text(fields.get("onExpiry"), where + ".onExpiry", 8) : "none";
            if (!onExpiry.equals("war") && !onExpiry.equals("none")) throw new IllegalArgumentException(where + ".onExpiry must be war or none");
        }
        List<String> endsIf = fields.has("endsIf") ? JsonFields.strings(fields.get("endsIf"), where + ".endsIf", END_EVENTS.size(), "[a-z_]{1,16}") : List.of();
        for (String event : endsIf)
            if (!END_EVENTS.contains(event)) throw new IllegalArgumentException(where + ".endsIf entries must be from " + END_EVENTS);
        return new TreatyTerms(type, payer, items, returnItems, everyDays, radius, deadline, onExpiry, endsIf);
    }

    private static void forbidUnless(JsonObject fields, String key, boolean allowed, String where, String type) {
        if (fields.has(key) && !allowed) throw new IllegalArgumentException(where + ": " + type + " treaties take no " + key);
    }

    /** Attacks and war declarations between the parties violate these types. */
    public boolean pacific() {
        return Set.of("non_aggression", "peace", "defense", "alliance", "vassalage").contains(type);
    }

    /** Parties of these types are told when the other is attacked. */
    public boolean mutualDefense() {
        return Set.of("defense", "alliance", "vassalage").contains(type);
    }

    public boolean endsOn(String event) {
        return endsIf != null && endsIf.contains(event);
    }

    public List<Obligation> obligations(String proposer, String partner) {
        List<Obligation> obligations = new ArrayList<>();
        if (payer == null) return obligations;
        String recipient = payer.equals(proposer) ? partner : proposer;
        obligations.add(new Obligation(payer, recipient, items));
        if (returnItems != null) obligations.add(new Obligation(recipient, payer, returnItems));
        return obligations;
    }

    public String summary() {
        StringBuilder text = new StringBuilder(type);
        if (payer != null) text.append(" ").append(payer).append(" pays ").append(items).append(" every ").append(everyDays).append("d");
        if (returnItems != null) text.append(", the other returns ").append(returnItems);
        if (maxRadius != null) text.append(" max claim radius ").append(maxRadius);
        if (deadlineDay != null) text.append(" deadline day ").append(deadlineDay).append(" then ").append(onExpiry);
        if (endsIf != null && !endsIf.isEmpty()) text.append(" ends if ").append(endsIf);
        return text.toString();
    }
}
