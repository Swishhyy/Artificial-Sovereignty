package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.Map;

/** What the panel may read from the running game. Implemented on the server thread by the game coordinator. */
public interface AdminWorld {
    ModConfiguration configuration();

    Map<String, KingdomState> kingdoms();

    int population();

    long[] serverTickNanos();

    float tickRate();

    String providerHealth(ModConfiguration.King king);

    String performanceReport();

    /** Load recovery, roster repairs and rollbacks of this world session, or why the mod is inactive. */
    default String integrity() {
        return "not reported";
    }

    /** Item counts of a loaded villager, or null when it is not loaded (which never means it died). */
    String inventory(String uuid);
}
