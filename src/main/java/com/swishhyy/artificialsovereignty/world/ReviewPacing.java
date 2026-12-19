package com.swishhyy.artificialsovereignty.world;

/**
 * When routine work outcomes (an action failing, a behavior finishing) may bring a King's strategic review
 * forward. A citizen whose step fails every few seconds must not turn a scheduled review into one model
 * call per cooldown, so these pull-ins wait at least {@link #ROUTINE_SPACING_TICKS} after the last request.
 * Diplomacy, damage and visitors keep their own immediate pull-ins. Minecraft-free.
 */
public final class ReviewPacing {
    /** Shortest delay before a pulled-in review (two seconds). */
    public static final long PULL_IN_DELAY_TICKS = 40;
    /** Least time between the last request and a review brought forward by routine outcomes (two minutes). */
    public static final long ROUTINE_SPACING_TICKS = 2400;

    private ReviewPacing() {}

    /** The review tick after a routine outcome at {@code now}; never later than the review already scheduled. */
    public static long afterRoutineOutcome(long nextReviewTick, long now, long lastRequestTick) {
        return Math.min(nextReviewTick, Math.max(now + PULL_IN_DELAY_TICKS, lastRequestTick + ROUTINE_SPACING_TICKS));
    }
}
