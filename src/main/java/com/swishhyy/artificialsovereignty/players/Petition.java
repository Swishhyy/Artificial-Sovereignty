package com.swishhyy.artificialsovereignty.players;

import java.util.Locale;
import java.util.Map;

/**
 * A structured request between a player and a King: a trade proposal, an agreement (peace,
 * alliance, non-aggression), an application for an office or for citizenship. Players file them;
 * the King answers through the "players" decision field. The King may also offer an agreement.
 * Player text in {@code text} is untrusted data.
 */
public final class Petition {
    public enum Kind {
        TRADE, PEACE, ALLIANCE, NON_AGGRESSION, OFFICE, CITIZENSHIP;

        public static Kind parse(String value) {
            try {
                return valueOf(value.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException unknown) {
                throw new IllegalArgumentException("Unknown petition kind " + value);
            }
        }

        public boolean agreement() {
            return this == PEACE || this == ALLIANCE || this == NON_AGGRESSION;
        }

        /** The relationship an active agreement of this kind sets for the player. */
        public String stance() {
            return this == ALLIANCE ? "allied" : "peaceful";
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Status {
        PENDING, OFFERED, ACCEPTED, COUNTERED, REJECTED, SETTLED, WITHDRAWN, EXPIRED;

        public boolean open() {
            return this == PENDING || this == OFFERED || this == ACCEPTED || this == COUNTERED;
        }
    }

    public String id;
    public String player;
    public String name;
    public Kind kind;
    /** For trades: what the player gives and what the King gives (the King's counter replaces both). */
    public Map<String, Integer> fromPlayer;
    public Map<String, Integer> fromKing;
    /** Office applied for, when kind is OFFICE. */
    public String office;
    public String text;
    public String reply;
    public long day;
    public long changedDay;
    public Status status;

    public Exchange exchange() {
        return new Exchange(fromPlayer, fromKing);
    }

    @Override public String toString() {
        String terms = kind == Kind.TRADE ? " gives " + fromPlayer + " for " + fromKing : kind == Kind.OFFICE ? " office " + office : "";
        return id + " " + kind.id() + " " + name + terms + " " + status.name().toLowerCase(Locale.ROOT) + " (day " + changedDay + ")"
            + (text == null ? "" : " says \"" + text + "\"") + (reply == null ? "" : " reply \"" + reply + "\"");
    }
}
