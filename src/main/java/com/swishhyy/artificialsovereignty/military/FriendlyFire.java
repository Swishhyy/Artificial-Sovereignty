package com.swishhyy.artificialsovereignty.military;

/**
 * Who a kingdom's citizens may strike. Only an explicit "hostile" stance permits force; neutral,
 * peaceful and allied subjects, the own kingdom, protected areas and creative/spectator players never are.
 */
public final class FriendlyFire {
    public static final String HOSTILE = "hostile";
    public static final String ALLIED = "allied";

    private FriendlyFire() {}

    /** A King or citizen of some kingdom; {@code stance} is the attacker's stance toward that kingdom's King. */
    public static boolean mayStrikeCitizen(boolean sameKingdom, boolean warfareAllowed, boolean inProtectedArea, String stance) {
        return !sameKingdom && warfareAllowed && !inProtectedArea && HOSTILE.equals(stance);
    }

    /**
     * Whether damage from an attacker of one kingdom to a victim of another (or the same) is friendly fire:
     * own kingdom, or a kingdom the attacker's King calls allied. Cancelled unless warfare.json allows it.
     */
    public static boolean isFriendly(boolean sameKingdom, String stance) {
        return sameKingdom || ALLIED.equals(stance);
    }

    public static boolean mayStrikePlayer(boolean hostilityAllowed, boolean creativeOrSpectator, boolean inProtectedArea, String stance) {
        return hostilityAllowed && !creativeOrSpectator && !inProtectedArea && HOSTILE.equals(stance);
    }
}
