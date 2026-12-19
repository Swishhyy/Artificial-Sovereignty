package com.swishhyy.artificialsovereignty.navigation;

import java.util.List;

/**
 * A comparable danger number for the hostiles a citizen can see, so templates and the King can tell
 * one stray zombie from an armed war band. Deliberately simple and Minecraft-free.
 */
public final class ThreatScore {
    private static final int MONSTER = 2;
    private static final int PLAYER = 3;
    private static final int ARMED = 1;
    private static final int STRONG = 1;
    private static final int CLOSE = 1;
    /** Health at or above this (a player's full health) counts as a strong opponent. */
    static final float STRONG_HEALTH = 20;

    /** One visible hostile: whether it is a player, holds something, its health and its distance. */
    public record Threat(boolean player, boolean armed, float health, double distance) {}

    private ThreatScore() {}

    /** Sum over threats: 2 per monster or 3 per player, +1 armed, +1 strong, +1 within half the radius. */
    public static int score(List<Threat> threats, double radius) {
        int total = 0;
        for (Threat threat : threats) {
            total += threat.player() ? PLAYER : MONSTER;
            if (threat.armed()) total += ARMED;
            if (threat.health() >= STRONG_HEALTH) total += STRONG;
            if (threat.distance() <= radius / 2) total += CLOSE;
        }
        return total;
    }
}
