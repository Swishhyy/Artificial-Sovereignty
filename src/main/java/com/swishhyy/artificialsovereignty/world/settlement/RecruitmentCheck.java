package com.swishhyy.artificialsovereignty.world.settlement;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Why the King could not recruit right now, from facts the game measured, so the blocker is visible in
 * the King's observation and journal. Minecraft-free so it is unit-testable.
 */
public final class RecruitmentCheck {
    static final String ALONE = "You have no citizens. Your own kingBehavior runs the same primitives citizens use,"
        + " so you can gather, craft and place what recruiting needs yourself.";
    static final int REVIEW_SOON_TICKS = 40;

    /** What the game measured around the King. */
    public record Facts(boolean founded, int breadCarried, int breadNeeded, boolean kingdomRoom, boolean worldRoom,
                        boolean bedRequired, boolean bedFound) {}

    private RecruitmentCheck() {}

    /** Every blocker, joined; empty when recruiting would succeed. */
    public static String blocker(Facts facts) {
        List<String> blockers = new ArrayList<>();
        if (!facts.founded()) blockers.add("your claim is not founded yet");
        if (!facts.kingdomRoom()) blockers.add("your kingdom is at the server's citizen cap");
        if (!facts.worldRoom()) blockers.add("the server's total villager cap is reached");
        if (facts.founded() && facts.bedRequired() && !facts.bedFound())
            blockers.add("no free, valid bed near you inside your claim (see housing)");
        if (facts.breadCarried() < facts.breadNeeded())
            blockers.add("you carry or store (in one loaded storage at most) " + facts.breadCarried() + " bread and recruiting one citizen uses " + facts.breadNeeded());
        return String.join("; ", blockers);
    }

    /** The observation for a blocker (null = not checked yet, empty = ready). */
    public static String observation(String blocker, boolean alone) {
        if (blocker == null) return alone ? ALONE : null;
        if (blocker.isEmpty()) return alone ? "\"recruit\":1 would succeed now. " + ALONE : null;
        return "recruiting is blocked: " + blocker + (alone ? ". " + ALONE : "");
    }

    /** True when the King should review soon: recruiting just became possible while the kingdom has no citizens. */
    public static boolean wake(String previous, String current, boolean alone) {
        return alone && current.isEmpty() && !current.equals(previous);
    }

    /**
     * Stores a fresh blocker. Only a change is journaled, so an unchanged blocker never adds events or
     * requests; when recruiting becomes possible for a kingdom without citizens the King reviews soon and
     * an exhausted administrator-granted starting recruitment gets another attempt.
     */
    public static void update(KingdomState state, String current, long tick, BiConsumer<String, String> events) {
        String previous = state.recruitmentBlocker;
        state.recruitmentBlocker = current;
        if (current.equals(previous)) return;
        events.accept("recruitment_status", current.isEmpty() ? "Recruiting is possible now." : "Recruiting is blocked: " + current);
        if (!wake(previous, current, state.workers.isEmpty())) return;
        state.nextReviewTick = Math.min(state.nextReviewTick, tick + REVIEW_SOON_TICKS);
        if (state.startingRecruitRemaining > 0 && state.startingRecruitAttempts <= 0) state.startingRecruitAttempts = 1;
    }
}
