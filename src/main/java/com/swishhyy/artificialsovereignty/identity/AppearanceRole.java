package com.swishhyy.artificialsovereignty.identity;

import java.util.List;
import java.util.Locale;

/** Visual category of a managed villager. NONE tells clients an entity is no longer managed. */
public enum AppearanceRole {
    NONE, COMMONER, OFFICER, SOLDIER, ROYAL;

    /** The default title every recruit starts with; it does not make an officer. */
    public static final String DEFAULT_TITLE = "Citizen";
    private static final List<String> SOLDIER_WORDS = List.of("soldier", "guard", "warrior", "knight", "squad",
        "archer", "militia", "sentry", "sentinel", "legion", "spear", "sword", "marshal", "army");
    /** Words that make a tradesperson's title an office, e.g. "Head Farmer" or "Master Smith". */
    private static final List<String> OFFICE_WORDS = List.of("chief", "head", "master", "overseer", "foreman", "steward",
        "minister", "lord", "lady", "chancellor", "director", "supervisor", "warden", "elder");

    /** Server-side category from the King-given title. */
    public static AppearanceRole of(boolean king, String title) {
        if (king) return ROYAL;
        if (title == null || title.isBlank() || title.strip().equalsIgnoreCase(DEFAULT_TITLE)) return COMMONER;
        String lower = title.toLowerCase(Locale.ROOT);
        for (String word : SOLDIER_WORDS) if (lower.contains(word)) return SOLDIER;
        if (Outfit.of(title) == Outfit.PLAIN) return OFFICER;
        for (String word : OFFICE_WORDS) if (lower.contains(word)) return OFFICER;
        return COMMONER;
    }

    /** Client-side refinement: anyone below royalty holding a weapon is drawn as a soldier. */
    public AppearanceRole armed(boolean holdingWeapon) {
        return holdingWeapon && (this == COMMONER || this == OFFICER) ? SOLDIER : this;
    }

    /** Null for ordinals outside the enum, so malformed network data is ignored rather than trusted. */
    public static AppearanceRole byOrdinal(int ordinal) {
        AppearanceRole[] roles = values();
        return ordinal >= 0 && ordinal < roles.length ? roles[ordinal] : null;
    }
}
