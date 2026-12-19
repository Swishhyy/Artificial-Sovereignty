package com.swishhyy.artificialsovereignty.players;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned switches for player commerce with Kings, stored in
 * config/artificial-sovereignty/players.json. Missing switches stay enabled so older files keep
 * the behaviour they had.
 */
public record PlayerSettings(Boolean allowTrading, Boolean allowContracts, Boolean allowDonations, Integer maxContracts)
    implements SettingsFile.Validated {
    public static final String FILE_NAME = "players.json";
    public static final int DEFAULT_MAX_CONTRACTS = 8;
    public static final int LIMIT_MAX_CONTRACTS = 32;

    // shortcut: one process-wide value set by the game on load/reload; decision handlers have no game access.
    private static volatile PlayerSettings active = defaults();

    public PlayerSettings {
        if (allowTrading == null) allowTrading = true;
        if (allowContracts == null) allowContracts = true;
        if (allowDonations == null) allowDonations = true;
        if (maxContracts == null) maxContracts = DEFAULT_MAX_CONTRACTS;
    }

    public static PlayerSettings defaults() {
        return new PlayerSettings(null, null, null, null);
    }

    public static PlayerSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, PlayerSettings.class, PlayerSettings::defaults);
    }

    public static PlayerSettings active() {
        return active;
    }

    /** The active settings with the King's overrides from king-overrides.json applied. */
    public static PlayerSettings forKing(String kingId) {
        return com.swishhyy.artificialsovereignty.config.KingOverrides.active().resolve(kingId,
            com.swishhyy.artificialsovereignty.config.KingOverrides.PLAYERS, active, PlayerSettings.class);
    }

    public static void activate(PlayerSettings settings) {
        settings.validate();
        active = settings;
    }

    @Override
    public void validate() {
        if (maxContracts < 0 || maxContracts > LIMIT_MAX_CONTRACTS)
            throw new IllegalArgumentException("maxContracts must be 0-" + LIMIT_MAX_CONTRACTS);
    }
}
