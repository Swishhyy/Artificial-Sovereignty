package com.swishhyy.artificialsovereignty.governance;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** The validated "treaties" field of a King decision and the transitions it performs on both parties' books. */
public record TreatyOrders(List<Proposal> propose, List<String> accept, List<String> reject, List<String> breaks) {
    public static final int MAX_ORDERS = 4;
    public static final int MAX_TERMS = 300;
    private static final Set<String> KEYS = Set.of("propose", "accept", "reject", "break");
    private static final Set<String> PROPOSAL_KEYS = Set.of("id", "with", "terms", "expiresDay");

    public record Proposal(String id, String with, String terms, Long expiresDay) {}

    /** A correspondence notice for another King's inbox. */
    public record Notice(String to, String text) {}

    public static TreatyOrders parse(JsonElement value) {
        if (!value.isJsonObject()) throw new IllegalArgumentException("treaties must be an object");
        JsonObject object = value.getAsJsonObject();
        for (String key : object.keySet())
            if (!KEYS.contains(key)) throw new IllegalArgumentException("Unknown treaties key " + key);
        List<Proposal> proposals = new ArrayList<>();
        for (JsonElement element : array(object, "propose")) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("Each treaty proposal must be an object");
            JsonObject proposal = element.getAsJsonObject();
            for (String key : proposal.keySet())
                if (!PROPOSAL_KEYS.contains(key)) throw new IllegalArgumentException("Unknown treaty proposal key " + key);
            String id = DecisionJson.text(proposal.get("id"), 32, "treaty id");
            if (!id.matches("[a-zA-Z0-9_-]{1,32}")) throw new IllegalArgumentException("Treaty id must match [a-zA-Z0-9_-]{1,32}");
            String terms = DecisionJson.text(proposal.get("terms"), MAX_TERMS, "treaty terms");
            if (terms.isBlank()) throw new IllegalArgumentException("Treaty terms must not be blank");
            Long expires = proposal.has("expiresDay") ? DecisionJson.whole(proposal.get("expiresDay"), 0, Long.MAX_VALUE / 2, "expiresDay") : null;
            proposals.add(new Proposal(id, DecisionJson.identifier(proposal.get("with"), "with"), terms, expires));
        }
        return new TreatyOrders(proposals, keys(object, "accept"), keys(object, "reject"), keys(object, "break"));
    }

    private static List<JsonElement> array(JsonObject object, String key) {
        if (!object.has(key)) return List.of();
        if (!object.get(key).isJsonArray()) throw new IllegalArgumentException("treaties." + key + " must be an array");
        var array = object.getAsJsonArray(key);
        if (array.size() > MAX_ORDERS) throw new IllegalArgumentException("At most " + MAX_ORDERS + " treaties." + key + " entries");
        return array.asList();
    }

    private static List<String> keys(JsonObject object, String key) {
        List<String> keys = new ArrayList<>();
        for (JsonElement element : array(object, key)) {
            String treaty = DecisionJson.text(element, 100, "treaty key");
            if (!treaty.matches("[^:\\s]{1,64}:[a-zA-Z0-9_-]{1,32}"))
                throw new IllegalArgumentException("Treaty keys look like proposerKingId:treatyId, got " + treaty);
            keys.add(treaty);
        }
        return keys;
    }

    /** Kings that receive correspondence (proposals and answers); breaking needs no envoy. */
    public Set<String> correspondents(String self) {
        var recipients = new java.util.LinkedHashSet<String>();
        propose.forEach(p -> recipients.add(p.with()));
        for (String key : accept) recipients.add(key.substring(0, key.indexOf(':')));
        for (String key : reject) recipients.add(key.substring(0, key.indexOf(':')));
        recipients.remove(self);
        return recipients;
    }

    /**
     * Applies every order for {@code self}. {@code books} maps a King id to its book, or null when
     * that kingdom cannot take part. Throws IllegalArgumentException on the first invalid order, so
     * run it on copies first to validate a decision without mutating anything.
     */
    public List<Notice> execute(String self, long day, Function<String, TreatyBook> books) {
        TreatyBook own = books.apply(self);
        List<Notice> notices = new ArrayList<>();
        for (Proposal proposal : propose) {
            TreatyBook partner = books.apply(proposal.with());
            if (partner == null) throw new IllegalArgumentException("No active kingdom " + proposal.with() + " to propose a treaty to");
            Treaty treaty = Treaty.propose(proposal.id(), self, proposal.with(), proposal.terms(), proposal.expiresDay(), day);
            own.add(treaty);
            partner.add(treaty.copy());
            own.note(day, "proposed treaty " + treaty.key() + " to " + proposal.with());
            partner.note(day, self + " proposed treaty " + treaty.key());
            notices.add(new Notice(proposal.with(), "[treaty proposal " + treaty.key()
                + (proposal.expiresDay() == null ? "" : ", expires day " + proposal.expiresDay()) + "] " + proposal.terms()));
        }
        for (String key : accept) notices.add(answer(self, day, books, own, key, true));
        for (String key : reject) notices.add(answer(self, day, books, own, key, false));
        for (String key : breaks) {
            Treaty treaty = require(own, key);
            treaty.breakBy(self, day);
            String other = treaty.other(self);
            own.note(day, self + " broke treaty " + key + " with " + other);
            TreatyBook theirs = books.apply(other);
            if (theirs != null) {
                theirs.mirror(treaty);
                theirs.note(day, self + " broke treaty " + key);
            }
            notices.add(new Notice(other, "[treaty broken " + key + "]"));
        }
        return notices;
    }

    private static Notice answer(String self, long day, Function<String, TreatyBook> books, TreatyBook own, String key, boolean accepted) {
        Treaty treaty = require(own, key);
        if (accepted) treaty.accept(self, day);
        else treaty.reject(self, day);
        String verb = accepted ? "accepted" : "rejected";
        own.note(day, verb + " treaty " + key);
        TreatyBook theirs = books.apply(treaty.proposer);
        if (theirs != null) {
            theirs.mirror(treaty);
            theirs.note(day, self + " " + verb + " treaty " + key);
        }
        return new Notice(treaty.proposer, "[treaty " + verb + " " + key + "]");
    }

    private static Treaty require(TreatyBook book, String key) {
        Treaty treaty = book.get(key);
        if (treaty == null) throw new IllegalArgumentException("No treaty " + key + " in your records");
        return treaty;
    }
}
