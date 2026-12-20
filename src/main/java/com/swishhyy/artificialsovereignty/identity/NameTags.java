package com.swishhyy.artificialsovereignty.identity;

/**
 * Custom names of managed villagers, shown after a flag mark in the kingdom's colour. The client
 * recognises managed villagers by {@link #MARK} until their appearance data arrives. Tags show
 * personal names, never UUIDs.
 */
public final class NameTags {
    /** Leads every managed villager's name tag; drawn in the kingdom's primary colour. */
    public static final String MARK = "\u2691 ";
    private static final String KING = "King ";
    private static final String FALLEN = "Fallen ";
    private static final String EXILED = "Exiled ";

    private NameTags() {}

    /** "King Aldric of Ashen Vale"; "King Aldric" when the realm shares his name; "Fallen King Aldric" with no realm. */
    public static String king(String kingId, KingdomIdentity identity, int generation, String personalName) {
        return king(RealmNames.of(identity, null), personalName);
    }

    public static String king(String realm, String personalName) {
        if (realm == null) return FALLEN + KING + personalName;
        return KING + personalName + (realm.equalsIgnoreCase(personalName) ? "" : " of " + realm);
    }

    /** "Aldric of Ashen Vale", or "Exiled Aldric" with no realm; a default name comes from the UUID. */
    public static String citizen(String kingId, KingdomIdentity identity, String title, String uuid, String givenName) {
        return citizen(RealmNames.of(identity, null), uuid, givenName);
    }

    public static String citizen(String realm, String uuid, String givenName) {
        String name = PersonalNames.of(uuid, givenName);
        return realm == null ? EXILED + name : name + " of " + realm;
    }

    /** True for a tag {@link #king} made, after the {@link #MARK}. */
    public static boolean isKing(String tag) {
        return tag.startsWith(MARK + KING) || tag.startsWith(MARK + FALLEN + KING);
    }
}
