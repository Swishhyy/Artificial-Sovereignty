package com.swishhyy.artificialsovereignty.players;

import java.util.Locale;

/**
 * What a player must do to earn a contract's reward. Deliveries move items in one exchange; the
 * other kinds count verified progress after the player accepts the contract: presence time (serve,
 * escort, build), reaching a place (explore) or witnessed kills (bounty).
 */
public enum ContractKind {
    DELIVER, SERVE, ESCORT, EXPLORE, BOUNTY, BUILD;

    /** Presence is sampled at this interval; one progress unit per sample. */
    public static final int PRESENCE_STEP_SECONDS = 5;
    public static final int MAX_MINUTES = 120;
    public static final int MAX_KILLS = 64;
    /** A builder must spend this long at the site while engaged, so a finished project is not free money. */
    public static final int BUILD_PRESENCE_STEPS = 60 / PRESENCE_STEP_SECONDS;
    public static final int BUILD_SITE_RADIUS = 16;
    private static final String POINT3 = "-?\\d{1,8},-?\\d{1,4},-?\\d{1,8}";
    private static final String POINT2 = "-?\\d{1,8},-?\\d{1,8}";
    private static final String UUID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final String ENTITY = "([a-z0-9_.-]{1,32}:)?[a-z0-9_./-]{1,64}";
    private static final String PLAYER = "player:[A-Za-z0-9_]{3,16}";
    private static final String KING = "king:[^:\\s]{1,64}";
    private static final String PROJECT = "[a-zA-Z0-9_-]{1,32}";

    public static ContractKind parse(String value) {
        try {
            return valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Unknown contract kind " + value + "; use deliver, serve, escort, explore, bounty or build");
        }
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Deliveries complete on hand-over; every other kind needs the player to accept first. */
    public boolean tracked() {
        return this != DELIVER;
    }

    /** One completion per player for places and buildings; shifts, escorts and bounties can be repeated. */
    public boolean repeatable() {
        return this != EXPLORE && this != BUILD;
    }

    /** Checks target, amount and radius for this kind; returns the canonical target (bare entity IDs gain minecraft:). */
    public String validate(String target, Integer amount, Integer radius, String where) {
        boolean needsAmount = this == SERVE || this == ESCORT;
        boolean allowsAmount = needsAmount || this == BOUNTY;
        boolean allowsRadius = this == SERVE || this == ESCORT || this == EXPLORE;
        if (this == DELIVER && target != null) throw new IllegalArgumentException(where + ": deliver contracts take no target");
        if (this != DELIVER && target == null) throw new IllegalArgumentException(where + ": " + id() + " contracts need a target");
        if (amount != null && !allowsAmount) throw new IllegalArgumentException(where + ": " + id() + " contracts take no amount");
        if (amount == null && needsAmount) throw new IllegalArgumentException(where + ": " + id() + " contracts need amount (minutes 1-" + MAX_MINUTES + ")");
        if (radius != null && !allowsRadius) throw new IllegalArgumentException(where + ": " + id() + " contracts take no radius");
        if (amount != null && (amount < 1 || amount > (this == BOUNTY ? MAX_KILLS : MAX_MINUTES)))
            throw new IllegalArgumentException(where + ": amount must be 1-" + (this == BOUNTY ? MAX_KILLS : MAX_MINUTES));
        if (radius != null && (radius < 4 || radius > (this == ESCORT ? 32 : 64)))
            throw new IllegalArgumentException(where + ": radius must be 4-" + (this == ESCORT ? 32 : 64));
        return switch (this) {
            case DELIVER -> null;
            case SERVE -> require(target, "claim|" + POINT3, where, "\"claim\" or x,y,z");
            case ESCORT -> require(target, UUID, where, "the UUID of one of your citizens");
            case EXPLORE -> require(target, POINT2, where, "x,z");
            case BUILD -> require(target, PROJECT, where, "one of your project IDs");
            case BOUNTY -> target.startsWith("player:") ? require(target, PLAYER, where, "player:<name>")
                : target.startsWith("king:") ? require(target, KING, where, "king:<id>")
                : Exchange.canonicalItem(require(target, ENTITY, where, "an entity type ID such as zombie"));
        };
    }

    private static String require(String target, String pattern, String where, String expected) {
        if (!target.matches(pattern)) throw new IllegalArgumentException(where + ": target must be " + expected + ", got " + target);
        return target;
    }

    /** Progress units needed to complete once. */
    public int required(Integer amount) {
        return switch (this) {
            case DELIVER -> 0;
            case SERVE, ESCORT -> amount * 60 / PRESENCE_STEP_SECONDS;
            case EXPLORE -> 1;
            case BOUNTY -> amount == null ? 1 : amount;
            case BUILD -> BUILD_PRESENCE_STEPS;
        };
    }

    /** Default radius when the King gives none. */
    public int radius(Integer radius) {
        if (radius != null) return radius;
        return this == ESCORT ? 12 : 16;
    }
}
