package com.swishhyy.artificialsovereignty.players;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A kingdom's bounded petition book. Unanswered petitions lapse after {@link #PENDING_DAYS}; an
 * accepted trade, counter-offer or royal offer must be settled in person within {@link #SETTLE_DAYS}.
 */
public final class Petitions {
    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();
    public static final int MAX_OPEN = 24;
    public static final int MAX_OPEN_PER_PLAYER = 3;
    public static final int MAX_CLOSED = 16;
    public static final int MAX_TEXT = 160;
    public static final int PENDING_DAYS = 7;
    public static final int SETTLE_DAYS = 3;

    private Map<String, Petition> petitions = new LinkedHashMap<>();
    private int next = 1;

    public Petition get(String id) {
        return petitions.get(id);
    }

    public List<Petition> open() {
        return petitions.values().stream().filter(petition -> petition.status.open()).toList();
    }

    public List<Petition> of(String player) {
        return petitions.values().stream().filter(petition -> petition.player.equals(player)).toList();
    }

    /** A player's new petition. Trades need items on both sides; other kinds may be filed once at a time. */
    public Petition file(String player, String name, Petition.Kind kind, String office, Map<String, Integer> fromPlayer,
                         Map<String, Integer> fromKing, String text, long day) {
        if (kind == Petition.Kind.TRADE && (fromPlayer.isEmpty() || fromKing.isEmpty()))
            throw new IllegalArgumentException("A trade proposal names what you give and what you want.");
        if (kind == Petition.Kind.TRADE) new Exchange(fromPlayer, fromKing);
        if (kind != Petition.Kind.TRADE && open().stream().anyMatch(p -> p.player.equals(player) && p.kind == kind))
            throw new IllegalArgumentException("You already have an open " + kind.id() + " petition here.");
        if (open().stream().filter(p -> p.player.equals(player)).count() >= MAX_OPEN_PER_PLAYER)
            throw new IllegalArgumentException("You already have " + MAX_OPEN_PER_PLAYER + " open petitions here; withdraw one first.");
        if (open().size() >= MAX_OPEN) throw new IllegalArgumentException("The King's petition book is full; try again later.");
        Petition petition = create(player, name, kind, day, Petition.Status.PENDING);
        petition.office = office;
        petition.fromPlayer = Map.copyOf(fromPlayer);
        petition.fromKing = Map.copyOf(fromKing);
        petition.text = trim(text);
        return petition;
    }

    /** The King's offer of an agreement to a player, who settles it to agree. */
    public Petition offer(String player, String name, Petition.Kind kind, String note, long day) {
        if (!kind.agreement()) throw new IllegalArgumentException("Only peace, alliance or non_aggression can be offered");
        if (open().size() >= MAX_OPEN) throw new IllegalArgumentException("Petition book is full (" + MAX_OPEN + " open)");
        Petition petition = create(player, name, kind, day, Petition.Status.OFFERED);
        petition.fromPlayer = Map.of();
        petition.fromKing = Map.of();
        petition.reply = trim(note);
        return petition;
    }

    /** The King's answer to a pending petition. A counter (trades only) replaces both sides of the exchange. */
    public void answer(String id, String decision, String reply, Map<String, Integer> playerGives, Map<String, Integer> kingGives, long day) {
        Petition petition = petitions.get(id);
        if (petition == null || petition.status != Petition.Status.PENDING)
            throw new IllegalArgumentException("players.answer: " + id + " is not a pending petition");
        switch (decision) {
            case "accept" -> petition.status = petition.kind == Petition.Kind.TRADE ? Petition.Status.ACCEPTED : Petition.Status.SETTLED;
            case "reject" -> petition.status = Petition.Status.REJECTED;
            case "counter" -> {
                if (petition.kind != Petition.Kind.TRADE) throw new IllegalArgumentException("players.answer: only trades can be countered");
                if (playerGives == null || kingGives == null)
                    throw new IllegalArgumentException("players.answer." + id + ": a counter needs playerGives and kingGives");
                new Exchange(playerGives, kingGives);
                petition.fromPlayer = Map.copyOf(playerGives);
                petition.fromKing = Map.copyOf(kingGives);
                petition.status = Petition.Status.COUNTERED;
            }
            default -> throw new IllegalArgumentException("players.answer." + id + ".decision must be accept, reject or counter");
        }
        petition.reply = trim(reply);
        petition.changedDay = day;
    }

    /** The petition this player may settle now: an accepted or countered trade, or an agreement the King offered. */
    public Petition settleable(String id, String player) {
        Petition petition = petitions.get(id);
        if (petition == null || !petition.player.equals(player))
            throw new IllegalArgumentException("You have no petition " + id + " here.");
        boolean trade = petition.kind == Petition.Kind.TRADE
            && (petition.status == Petition.Status.ACCEPTED || petition.status == Petition.Status.COUNTERED);
        if (!trade && petition.status != Petition.Status.OFFERED)
            throw new IllegalArgumentException("Petition " + id + " is " + petition.status.name().toLowerCase(java.util.Locale.ROOT) + "; nothing to settle.");
        return petition;
    }

    public void settled(String id, long day) {
        Petition petition = petitions.get(id);
        petition.status = Petition.Status.SETTLED;
        petition.changedDay = day;
    }

    public void withdraw(String id, String player, long day) {
        Petition petition = petitions.get(id);
        if (petition == null || !petition.player.equals(player) || !petition.status.open())
            throw new IllegalArgumentException("You have no open petition " + id + " here.");
        petition.status = Petition.Status.WITHDRAWN;
        petition.changedDay = day;
        prune();
    }

    /** Ends lapsed petitions and returns them. */
    public List<Petition> expire(long day) {
        List<Petition> lapsed = new ArrayList<>();
        for (Petition petition : petitions.values()) {
            boolean due = petition.status == Petition.Status.PENDING ? day - petition.changedDay > PENDING_DAYS
                : petition.status.open() && day - petition.changedDay > SETTLE_DAYS;
            if (!due) continue;
            petition.status = Petition.Status.EXPIRED;
            petition.changedDay = day;
            lapsed.add(petition);
        }
        if (!lapsed.isEmpty()) prune();
        return lapsed;
    }

    public Petitions copy() {
        return GSON.fromJson(GSON.toJson(this), Petitions.class);
    }

    private Petition create(String player, String name, Petition.Kind kind, long day, Petition.Status status) {
        Petition petition = new Petition();
        petition.id = "p" + next++;
        petition.player = player;
        petition.name = name;
        petition.kind = kind;
        petition.day = day;
        petition.changedDay = day;
        petition.status = status;
        petitions.put(petition.id, petition);
        prune();
        return petition;
    }

    private void prune() {
        List<String> closed = petitions.values().stream().filter(petition -> !petition.status.open()).map(petition -> petition.id).toList();
        for (int i = 0; i < closed.size() - MAX_CLOSED; i++) petitions.remove(closed.get(i));
    }

    private static String trim(String text) {
        if (text == null || text.isBlank()) return null;
        String stripped = text.strip();
        return stripped.length() > MAX_TEXT ? stripped.substring(0, MAX_TEXT) : stripped;
    }
}
