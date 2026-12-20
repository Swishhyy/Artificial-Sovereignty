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
    private static final String PLAIN_TITLE = "Citizen";

    private NameTags() {}

    /** E.g. "King Aldric of Ashen Vale", or "King Aldric" when the realm shares his name. */
    public static String king(String kingId, KingdomIdentity identity, int generation, String personalName) {
        String realm = realm(kingId, identity);
        return KING + personalName + (realm.equalsIgnoreCase(personalName) ? "" : " of " + realm);
    }

    /** E.g. "Aldric, Smith of Ashen Vale" or "Aldric of Ashen Vale", with a default name from the UUID. */
    public static String citizen(String kingId, KingdomIdentity identity, String title, String uuid, String givenName) {
        String role = title == null || title.isBlank() || title.equalsIgnoreCase(PLAIN_TITLE) ? "" : ", " + title;
        return PersonalNames.of(uuid, givenName) + role + " of " + realm(kingId, identity);
    }

    /** True for a tag {@link #king} made, after the {@link #MARK}. */
    public static boolean isKing(String tag) {
        return tag.startsWith(MARK + KING);
    }

    private static String realm(String kingId, KingdomIdentity identity) {
        return identity == null ? kingId : identity.name;
    }
}
