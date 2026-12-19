package com.swishhyy.artificialsovereignty.identity;

import java.util.UUID;

/**
 * Personal names for Kings and citizens. A King-given name wins; otherwise a readable default is derived
 * from the villager's UUID, so it is stable across saves, reloads and restarts without being stored.
 * About 4,600 combinations: unique enough to tell a kingdom's people apart, not a guaranteed identifier.
 */
public final class PersonalNames {
    private static final String[] STARTS = {"Al", "Bra", "Cor", "Da", "El", "Fen", "Gar", "Hal", "Is", "Jor", "Ka", "Lin",
        "Mar", "Nor", "Os", "Per", "Quen", "Ros", "Sel", "Tor", "Ul", "Vel", "Wen", "Yr"};
    private static final String[] MIDDLES = {"", "a", "e", "i", "o", "an", "el", "or", "u", "ri", "en", "is"};
    private static final String[] ENDS = {"ric", "wen", "dan", "mir", "eth", "ra", "on", "ia", "as", "wyn", "dor", "is",
        "ek", "ard", "ine", "o"};

    private PersonalNames() {}

    public static String of(String uuid, String givenName) {
        return givenName != null && !givenName.isBlank() ? givenName : generated(uuid);
    }

    /** The default name for a UUID; a malformed or missing UUID falls back to hashing the text. */
    public static String generated(String uuid) {
        long bits = bits(uuid);
        int start = (int) Math.floorMod(bits, (long) STARTS.length);
        int middle = (int) Math.floorMod(bits / STARTS.length, (long) MIDDLES.length);
        int end = (int) Math.floorMod(bits / ((long) STARTS.length * MIDDLES.length), (long) ENDS.length);
        return STARTS[start] + MIDDLES[middle] + ENDS[end];
    }

    private static long bits(String uuid) {
        if (uuid == null) return 0;
        try {
            UUID parsed = UUID.fromString(uuid);
            return parsed.getMostSignificantBits() ^ parsed.getLeastSignificantBits();
        } catch (IllegalArgumentException notUuid) {
            return uuid.hashCode();
        }
    }
}
