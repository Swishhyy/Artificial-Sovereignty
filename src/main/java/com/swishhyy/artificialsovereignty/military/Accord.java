package com.swishhyy.artificialsovereignty.military;

import java.util.Locale;

/**
 * A binding agreement between two Kings, kept only by the proposer's military record. Unlike a free-text
 * treaty, its effects are applied by the mod when the partner accepts: peace ends both declarations,
 * a cession moves a square of territory, a merger folds one kingdom into the other.
 */
public final class Accord {
    public enum Status { PROPOSED, ACCEPTED, REJECTED, WITHDRAWN, FAILED;
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Which party gives up territory or its crown. */
    public static final String PROPOSER = "proposer";
    public static final String PARTNER = "partner";

    /** A square (half-width radius) given by {@code by}; it must lie wholly inside that party's claim when accepted. */
    public record Cession(String by, int x, int z, int radius) {}

    public String id;
    public String proposer;
    public String partner;
    public String terms;
    public boolean peace;
    public Cession cede;
    /** The party absorbed by a merger, or null. */
    public String merge;
    public Status status = Status.PROPOSED;
    public long proposedDay;
    public long changedDay;
    /** Why applying the accepted accord failed, when it did. */
    public String failure;

    public String key() {
        return proposer + ":" + id;
    }

    /** King id of {@code PROPOSER} or {@code PARTNER}. */
    public String party(String role) {
        return PROPOSER.equals(role) ? proposer : partner;
    }

    public String effects() {
        StringBuilder text = new StringBuilder();
        if (peace) text.append("peace");
        if (cede != null) text.append(text.isEmpty() ? "" : ", ").append(party(cede.by())).append(" cedes r").append(cede.radius())
            .append(" at ").append(cede.x()).append(',').append(cede.z());
        if (merge != null) text.append(text.isEmpty() ? "" : ", ").append(party(merge)).append(" merges into ")
            .append(party(PROPOSER.equals(merge) ? PARTNER : PROPOSER));
        return text.isEmpty() ? "terms only" : text.toString();
    }

    @Override public String toString() {
        return key() + " " + proposer + "->" + partner + " " + status.id() + " day " + changedDay + " [" + effects() + "]"
            + (failure == null ? "" : " failed: " + failure) + " terms: \"" + terms + "\"";
    }
}
