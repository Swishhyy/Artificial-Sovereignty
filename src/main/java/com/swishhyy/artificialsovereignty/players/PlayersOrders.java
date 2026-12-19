package com.swishhyy.artificialsovereignty.players;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The validated "players" decision field: answers to petitions, agreement offers, ended
 * agreements, appointments, a proclamation and warnings. Parsing never touches kingdom state.
 */
public record PlayersOrders(Map<String, Answer> answers, List<Offer> offers, List<String> end,
                            Map<String, String> appoint, String announce, Map<String, String> warn) {
    public static final int MAX_ANSWERS = 8;
    public static final int MAX_OFFERS = 4;
    public static final int MAX_ENDS = 4;
    public static final int MAX_APPOINTMENTS = 8;
    public static final int MAX_WARNINGS = 4;
    public static final int MAX_OFFICE = 40;
    public static final String PLAYER_NAME = "[A-Za-z0-9_]{3,16}";
    public static final String NO_OFFICE = "none";
    private static final Set<String> KEYS = Set.of("answer", "offer", "end", "appoint", "announce", "warn");
    private static final Set<String> ANSWER_KEYS = Set.of("decision", "reply", "playerGives", "kingGives");
    private static final Set<String> OFFER_KEYS = Set.of("player", "kind", "note");
    private static final Set<String> DECISIONS = Set.of("accept", "reject", "counter");

    public record Answer(String decision, String reply, Map<String, Integer> playerGives, Map<String, Integer> kingGives) {}

    public record Offer(String player, Petition.Kind kind, String note) {}

    public static PlayersOrders parse(JsonElement value) {
        JsonObject field = JsonFields.object(value, "players");
        JsonFields.onlyKeys(field, KEYS, "players");
        Map<String, Answer> answers = new LinkedHashMap<>();
        if (field.has("answer")) {
            JsonObject entries = JsonFields.object(field.get("answer"), "players.answer");
            if (entries.size() > MAX_ANSWERS) throw new IllegalArgumentException("players.answer allows at most " + MAX_ANSWERS + " petitions");
            for (var entry : entries.entrySet()) answers.put(entry.getKey(), answer(entry.getKey(), entry.getValue()));
        }
        List<Offer> offers = new ArrayList<>();
        if (field.has("offer"))
            for (JsonElement element : JsonFields.array(field.get("offer"), "players.offer", MAX_OFFERS)) {
                JsonObject offer = JsonFields.object(element, "players.offer entry");
                JsonFields.onlyKeys(offer, OFFER_KEYS, "players.offer entry");
                Petition.Kind kind = Petition.Kind.parse(JsonFields.text(offer.get("kind"), "players.offer.kind", 16));
                if (!kind.agreement()) throw new IllegalArgumentException("players.offer.kind must be peace, alliance or non_aggression");
                String note = offer.has("note") ? JsonFields.text(offer.get("note"), "players.offer.note", Petitions.MAX_TEXT) : null;
                offers.add(new Offer(JsonFields.matching(offer.get("player"), "players.offer.player", PLAYER_NAME), kind, note));
            }
        List<String> end = field.has("end") ? JsonFields.strings(field.get("end"), "players.end", MAX_ENDS, "a[0-9]{1,6}") : List.of();
        Map<String, String> appoint = new LinkedHashMap<>();
        if (field.has("appoint")) {
            JsonObject entries = JsonFields.object(field.get("appoint"), "players.appoint");
            if (entries.size() > MAX_APPOINTMENTS) throw new IllegalArgumentException("players.appoint allows at most " + MAX_APPOINTMENTS + " players");
            for (var entry : entries.entrySet()) {
                if (!entry.getKey().matches(PLAYER_NAME)) throw new IllegalArgumentException("players.appoint keys are player names, got " + entry.getKey());
                appoint.put(entry.getKey(), JsonFields.text(entry.getValue(), "players.appoint." + entry.getKey(), MAX_OFFICE));
            }
        }
        String announce = field.has("announce") ? JsonFields.text(field.get("announce"), "players.announce", PlayerRelations.MAX_ANNOUNCEMENT) : null;
        Map<String, String> warn = new LinkedHashMap<>();
        if (field.has("warn")) {
            JsonObject entries = JsonFields.object(field.get("warn"), "players.warn");
            if (entries.size() > MAX_WARNINGS) throw new IllegalArgumentException("players.warn allows at most " + MAX_WARNINGS + " players");
            for (var entry : entries.entrySet()) {
                if (!entry.getKey().matches(PLAYER_NAME)) throw new IllegalArgumentException("players.warn keys are player names, got " + entry.getKey());
                warn.put(entry.getKey(), JsonFields.text(entry.getValue(), "players.warn." + entry.getKey(), Petitions.MAX_TEXT));
            }
        }
        return new PlayersOrders(answers, offers, end, appoint, announce, warn);
    }

    private static Answer answer(String id, JsonElement element) {
        String where = "players.answer." + id;
        if (!id.matches("p[0-9]{1,6}")) throw new IllegalArgumentException("players.answer keys are petition IDs such as p3, got " + id);
        JsonObject answer = JsonFields.object(element, where);
        JsonFields.onlyKeys(answer, ANSWER_KEYS, where);
        String decision = JsonFields.text(answer.get("decision"), where + ".decision", 8);
        if (!DECISIONS.contains(decision)) throw new IllegalArgumentException(where + ".decision must be accept, reject or counter");
        String reply = answer.has("reply") ? JsonFields.text(answer.get("reply"), where + ".reply", Petitions.MAX_TEXT) : null;
        boolean counter = decision.equals("counter");
        if (!counter && (answer.has("playerGives") || answer.has("kingGives")))
            throw new IllegalArgumentException(where + ": only a counter names playerGives and kingGives");
        Map<String, Integer> playerGives = counter ? JsonFields.items(answer.get("playerGives"), where + ".playerGives") : null;
        Map<String, Integer> kingGives = counter ? JsonFields.items(answer.get("kingGives"), where + ".kingGives") : null;
        if (counter) new Exchange(playerGives, kingGives);
        return new Answer(decision, reply, playerGives, kingGives);
    }

    /** Item IDs the world side must check against the live registry. */
    public List<String> itemIds() {
        List<String> ids = new ArrayList<>();
        for (Answer answer : answers.values())
            if (answer.playerGives() != null) {
                ids.addAll(answer.playerGives().keySet());
                ids.addAll(answer.kingGives().keySet());
            }
        return ids;
    }
}
