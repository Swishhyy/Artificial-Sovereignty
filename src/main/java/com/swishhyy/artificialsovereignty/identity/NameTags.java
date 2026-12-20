package com.swishhyy.artificialsovereignty.identity;

/**
 * Custom names of managed villagers. The "AS " and "AS King " prefixes are kept because the server
 * and older clients recognise managed villagers by them. Tags show personal names, never UUIDs.
 */
public final class NameTags {
    private NameTags() {}

    /** E.g. "AS King Aldric [Ashen Vale] #2"; {@code personalName} comes from {@link PersonalNames#of}. */
    public static String king(String kingId, KingdomIdentity identity, int generation, String personalName) {
        return "AS King " + personalName + " [" + realm(kingId, identity) + "] #" + generation;
    }

    /** E.g. "AS Smith Aldric [Ashen Vale]", with a default name from the UUID when the King gave none. */
    public static String citizen(String kingId, KingdomIdentity identity, String title, String uuid, String givenName) {
        return "AS " + title + " " + PersonalNames.of(uuid, givenName) + " [" + realm(kingId, identity) + "]";
    }

    private static String realm(String kingId, KingdomIdentity identity) {
        return identity == null ? kingId : identity.name;
    }
}
