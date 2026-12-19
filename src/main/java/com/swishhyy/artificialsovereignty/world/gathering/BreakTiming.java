package com.swishhyy.artificialsovereignty.world.gathering;

/** Vanilla block-breaking time converted to primitive attempts. Minecraft-free. */
public final class BreakTiming {
    /** One primitive attempt happens once per second. */
    public static final int GAME_TICKS_PER_ATTEMPT = 20;
    private static final int CORRECT_TOOL_DIVISOR = 30;
    private static final int WRONG_TOOL_DIVISOR = 100;

    private BreakTiming() {}

    /**
     * Attempts needed to break a block, following the survival formula
     * ticks = ceil(hardness * (30 if the tool may harvest it, else 100) / toolSpeed).
     */
    public static int attempts(float hardness, float toolSpeed, boolean harvestable) {
        if (hardness < 0) throw new IllegalArgumentException("Unbreakable block");
        if (toolSpeed <= 0) throw new IllegalArgumentException("Invalid tool speed");
        if (hardness == 0) return 1;
        double ticks = Math.ceil(hardness * (harvestable ? CORRECT_TOOL_DIVISOR : WRONG_TOOL_DIVISOR) / toolSpeed);
        return (int) Math.max(1, Math.ceil(ticks / GAME_TICKS_PER_ATTEMPT));
    }
}
