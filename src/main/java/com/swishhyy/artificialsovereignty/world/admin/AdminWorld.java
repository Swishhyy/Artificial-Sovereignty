package com.swishhyy.artificialsovereignty.world.admin;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.WorldAccessSettings;
import com.swishhyy.artificialsovereignty.llm.ProviderSettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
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
    /**
     * Facts read from a loaded villager (position, health, equipment, inventory), or null when it is not
     * loaded, which never means it died.
     */
    Map<String, String> citizenEntity(String uuid);

    /**
     * The labelled sections the King's own observation shows (food, storage, construction, tasks,
     * military, treaties, housing and so on), rendered on the server thread; empty when the King is unknown.
     */
    Map<String, String> civilization(String kingId);

    ProviderSettings providerSettings();

    /** Whether the named environment variable holds a non-blank value. Never reveals the name or value to clients. */
    boolean environmentVariableSet(String name);

    /** The UTC day daily provider budgets count against. */
    long providerDay();

    /** Succession settings in force for this King, with its per-King overrides applied. */
    SuccessionSettings succession(String kingId);

    /** Single-value settings of each file-backed scope as its file holds them, or its load error (see {@link SettingsScopes#read}). */
    Map<String, Map<String, String>> settingsFiles();

    WorldAccessSettings worldAccess();
}
