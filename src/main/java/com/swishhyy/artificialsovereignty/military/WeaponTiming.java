package com.swishhyy.artificialsovereignty.military;

/** Vanilla attack timing in game ticks, from a weapon's attack speed attribute (attacks per second). */
public final class WeaponTiming {
    /** Player base values the held item's attribute modifiers apply to (vanilla Player attributes). */
    public static final double BASE_ATTACK_DAMAGE = 1.0;
    public static final double BASE_ATTACK_SPEED = 4.0;
    /** Full bow draw (vanilla BowItem reaches full power after 20 ticks) and crossbow charge (25 ticks). */
    public static final int BOW_DRAW_TICKS = 20;
    public static final int CROSSBOW_CHARGE_TICKS = 25;
    private static final int TICKS_PER_SECOND = 20;
    /** Slowest supported weapon: one swing per five seconds. */
    static final int MAX_COOLDOWN_TICKS = 100;

    private WeaponTiming() {}

    /** Ticks until a full-strength swing is available again: vanilla's 20 / attack speed, rounded up. */
    public static int cooldownTicks(double attackSpeed) {
        if (!(attackSpeed > 0)) return MAX_COOLDOWN_TICKS;
        return (int) Math.min(MAX_COOLDOWN_TICKS, Math.max(1, Math.ceil(TICKS_PER_SECOND / attackSpeed)));
    }

    /** Whether a swing is allowed at {@code now}; a negative {@code lastStrike} means never struck. */
    public static boolean ready(long now, long lastStrike, int cooldownTicks) {
        return lastStrike < 0 || now - lastStrike >= cooldownTicks;
    }
}
