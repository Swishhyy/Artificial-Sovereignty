package com.swishhyy.artificialsovereignty.identity;

/**
 * Custom names of managed villagers. The "AS " and "AS King " prefixes are kept because the server
 * and older clients recognise managed villagers by them.
 */
public final class NameTags {
    private static final int SHORT_UUID = 8;

    private NameTags() {}

    public static String king(String kingId, KingdomIdentity identity, int generation) {
        return "AS King " + realm(kingId, identity) + " #" + generation;
    }

    public static String citizen(String kingId, KingdomIdentity identity, String title, String uuid) {
        return citizen(kingId, identity, title, uuid, null);
    }

    /** With a King-given personal name after the title, e.g. "AS Smith Aldric [Ashen Vale] 01234567". */
    public static String citizen(String kingId, KingdomIdentity identity, String title, String uuid, String givenName) {
        return "AS " + title + (givenName == null ? "" : " " + givenName) + " [" + realm(kingId, identity) + "] "
            + uuid.substring(0, Math.min(SHORT_UUID, uuid.length()));
    }

    private static String realm(String kingId, KingdomIdentity identity) {
        return identity == null ? kingId : identity.name;
    }
}
