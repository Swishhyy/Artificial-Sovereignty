package com.swishhyy.artificialsovereignty.world.survival;

import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import java.util.Map;

/** check_condition conditions about the actor's own safety. Read-only. */
public final class SurvivalConditions {
    static final int DEFAULT_SECONDS = 10;

    private SurvivalConditions() {}

    /** condition=hurt_recently seconds (1-60, default 10): the actor took damage within that many seconds. */
    public static boolean hurtRecently(ActionContext context, Map<String, String> args) {
        int seconds = GatheringSupport.number(args, "seconds", DEFAULT_SECONDS, 1, HurtMemory.MAX_SECONDS);
        return HurtMemory.hurtWithin(context.actor().getUUID(), context.server().getTickCount(), seconds);
    }
}
