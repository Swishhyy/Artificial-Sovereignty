package com.swishhyy.artificialsovereignty.players;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned switches for player interaction with Kings, stored in
 * config/artificial-sovereignty/players.json. Missing switches stay enabled so older files keep
 * the behaviour they had.
 *
 * @param allowKingChat            free "@king" chat reaches the King's provider; off keeps only the deterministic commands
 * @param kingChatCooldownSeconds  0 = none; minimum seconds between one player's provider-bound messages (default 60)
 * @param allowCitizenDialogue     right-clicking a citizen answers with its deterministic status
 * @param allowPetitions           players may file trade proposals, applications and agreement petitions
 * @param allowAgreements          Kings and players may make peace, alliance and non-aggression agreements
 * @param allowCitizenInventoryEdit sneak-right-clicking a citizen or King opens its live inventory for adding/removing items
 */
public record PlayerSettings(Boolean allowTrading, Boolean allowContracts, Boolean allowDonations, Integer maxContracts,
                             Boolean allowKingChat, Integer kingChatCooldownSeconds, Boolean allowCitizenDialogue,
                             Boolean allowPetitions, Boolean allowAgreements, Boolean allowCitizenInventoryEdit)
    implements SettingsFile.Validated {
    public static final String FILE_NAME = "rules/players.json";
    public static final int DEFAULT_MAX_CONTRACTS = 8;
    public static final int LIMIT_MAX_CONTRACTS = 32;
    public static final int MAX_CHAT_COOLDOWN_SECONDS = 3600;
    /** One provider-bound message per player per minute, so one player cannot take every request slot. */
    public static final int DEFAULT_KING_CHAT_COOLDOWN_SECONDS = 10;

    // shortcut: one process-wide value set by the game on load/reload; decision handlers have no game access.
    private static volatile PlayerSettings active = defaults();

    public PlayerSettings {
        if (allowTrading == null) allowTrading = true;
        if (allowContracts == null) allowContracts = true;
        if (allowDonations == null) allowDonations = true;
        if (maxContracts == null) maxContracts = DEFAULT_MAX_CONTRACTS;
        if (allowKingChat == null) allowKingChat = true;
        if (kingChatCooldownSeconds == null) kingChatCooldownSeconds = DEFAULT_KING_CHAT_COOLDOWN_SECONDS;
        if (allowCitizenDialogue == null) allowCitizenDialogue = true;
        if (allowPetitions == null) allowPetitions = true;
        if (allowAgreements == null) allowAgreements = true;
        if (allowCitizenInventoryEdit == null) allowCitizenInventoryEdit = true;
    }

    /** Compatibility constructor before {@code allowCitizenInventoryEdit} existed. */
    public PlayerSettings(Boolean allowTrading, Boolean allowContracts, Boolean allowDonations, Integer maxContracts,
                          Boolean allowKingChat, Integer kingChatCooldownSeconds, Boolean allowCitizenDialogue,
                          Boolean allowPetitions, Boolean allowAgreements) {
        this(allowTrading, allowContracts, allowDonations, maxContracts, allowKingChat, kingChatCooldownSeconds,
            allowCitizenDialogue, allowPetitions, allowAgreements, null);
    }

    public static PlayerSettings defaults() {
        return new PlayerSettings(null, null, null, null, null, null, null, null, null, null);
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
        if (kingChatCooldownSeconds < 0 || kingChatCooldownSeconds > MAX_CHAT_COOLDOWN_SECONDS)
            throw new IllegalArgumentException("kingChatCooldownSeconds must be 0-" + MAX_CHAT_COOLDOWN_SECONDS);
    }
}
