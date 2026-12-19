package com.swishhyy.artificialsovereignty.players;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Formal agreements between a kingdom and individual players (peace, alliance, non-aggression).
 * One agreement per player is active at a time; a new one supersedes it. Harm by either side while
 * an agreement is active breaks it, and the record says who broke it.
 */
public final class Agreements {
    public static final int MAX_ACTIVE = 64;
    public static final int MAX_ENDED = 16;

    public enum Status { ACTIVE, ENDED, BROKEN }

    public static final class Agreement {
        public String id;
        public String player;
        public String name;
        public Petition.Kind kind;
        public long since;
        public Status status = Status.ACTIVE;
        /** "player", "king" or "superseded"; null while active. */
        public String endedBy;
        public Long endedDay;

        @Override public String toString() {
            return id + " " + kind.id() + " with " + name + " since day " + since + " " + status.name().toLowerCase(java.util.Locale.ROOT)
                + (endedBy == null ? "" : " by " + endedBy + " day " + endedDay);
        }
    }

    private Map<String, Agreement> agreements = new LinkedHashMap<>();
    private int next = 1;

    public Agreement active(String player) {
        return agreements.values().stream().filter(a -> a.status == Status.ACTIVE && a.player.equals(player)).findFirst().orElse(null);
    }

    public Agreement get(String id) {
        return agreements.get(id);
    }

    public List<Agreement> all() {
        return List.copyOf(agreements.values());
    }

    public Agreement activate(String player, String name, Petition.Kind kind, long day) {
        if (!kind.agreement()) throw new IllegalArgumentException(kind.id() + " is not an agreement");
        Agreement previous = active(player);
        if (previous != null) close(previous, Status.ENDED, "superseded", day);
        if (agreements.values().stream().filter(a -> a.status == Status.ACTIVE).count() >= MAX_ACTIVE)
            throw new IllegalArgumentException("At most " + MAX_ACTIVE + " active player agreements");
        Agreement agreement = new Agreement();
        agreement.id = "a" + next++;
        agreement.player = player;
        agreement.name = name;
        agreement.kind = kind;
        agreement.since = day;
        agreements.put(agreement.id, agreement);
        prune();
        return agreement;
    }

    /** Ends an agreement by "king" or "player"; ending is not breaking. */
    public Agreement end(String id, String party, long day) {
        Agreement agreement = agreements.get(id);
        if (agreement == null || agreement.status != Status.ACTIVE)
            throw new IllegalArgumentException(id + " is not an active agreement");
        close(agreement, Status.ENDED, party, day);
        return agreement;
    }

    public Agreements copy() {
        Agreements copy = new Agreements();
        agreements.forEach((id, agreement) -> {
            Agreement clone = new Agreement();
            clone.id = agreement.id;
            clone.player = agreement.player;
            clone.name = agreement.name;
            clone.kind = agreement.kind;
            clone.since = agreement.since;
            clone.status = agreement.status;
            clone.endedBy = agreement.endedBy;
            clone.endedDay = agreement.endedDay;
            copy.agreements.put(id, clone);
        });
        copy.next = next;
        return copy;
    }

    /** Marks the player's active agreement broken by "player" or "king"; returns it, or null when none was active. */
    public Agreement breakBy(String player, String party, long day) {
        Agreement agreement = active(player);
        if (agreement != null) close(agreement, Status.BROKEN, party, day);
        return agreement;
    }

    private void close(Agreement agreement, Status status, String party, long day) {
        agreement.status = status;
        agreement.endedBy = party;
        agreement.endedDay = day;
        prune();
    }

    private void prune() {
        List<String> ended = new ArrayList<>();
        agreements.values().stream().filter(a -> a.status != Status.ACTIVE).forEach(a -> ended.add(a.id));
        for (int i = 0; i < ended.size() - MAX_ENDED; i++) agreements.remove(ended.get(i));
    }
}
