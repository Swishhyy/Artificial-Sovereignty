package com.swishhyy.artificialsovereignty.world.settlement;

import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;

/** The King's "founding" and "recruitment" observations. */
public final class FoundingSection {
    public static final int MAX_CHARACTERS = 1600;
    public static final int MAX_RECRUITMENT_CHARACTERS = 500;

    private FoundingSection() {}

    /** Scouting status, surveyed sites and how to choose; null once the claim is founded. */
    public static String render(ObservationContext context) {
        if (!context.kingdom().scouting()) return null;
        return context.kingdom().settlement.render(context.server().overworld().getGameTime(), SettlementSettings.active().scoutRadius());
    }

    /** What blocks "recruit":1, if anything; always shown while the kingdom has no citizens, never when it has some and could recruit. */
    public static String recruitment(ObservationContext context) {
        return RecruitmentCheck.observation(context.kingdom().recruitmentBlocker, context.kingdom().workers.isEmpty());
    }
}
