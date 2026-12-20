package com.swishhyy.artificialsovereignty.identity;

/**
 * The name a kingdom is shown by: the name its King chose, else its government's name. A kingdom with neither has no
 * name yet; it is never shown by the administrator's config id.
 */
public final class RealmNames {
    /** How chat and player screens refer to a kingdom that has no name yet. */
    public static final String UNNAMED = "an unnamed realm";

    private RealmNames() {}

    /** The chosen name, or null when the kingdom has none yet. */
    public static String of(KingdomIdentity identity, String governmentName) {
        if (identity != null && identity.name != null && !identity.name.isBlank()) return identity.name;
        if (governmentName != null && !governmentName.isBlank()) return governmentName;
        return null;
    }

    public static String orUnnamed(KingdomIdentity identity, String governmentName) {
        String name = of(identity, governmentName);
        return name == null ? UNNAMED : name;
    }
}
