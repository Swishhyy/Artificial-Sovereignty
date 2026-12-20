package com.swishhyy.artificialsovereignty.governance;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server switches for the retaliation actions in config/artificial-sovereignty/retaliation.json. Each action can be
 * turned off on its own; player hostility, protected areas and creative/spectator immunity apply on top of these.
 *
 * @param maxPerPlayerPerDay  completed retaliations (a pet killed, a player entombed, a container seized) one kingdom
 *                            may carry out against one player per game day
 * @param respawnGraceSeconds a player who respawned this recently is left alone
 */
public record RetaliationSettings(Boolean huntPlayer, Boolean seizeFromContainer, Boolean harmPet, Boolean entomb,
                                  Integer maxPerPlayerPerDay, Integer respawnGraceSeconds) implements SettingsFile.Validated {
    public static final String FILE_NAME = "rules/retaliation.json";
    private static volatile RetaliationSettings active = defaults();

    public RetaliationSettings {
        if (huntPlayer == null) huntPlayer = true;
        if (seizeFromContainer == null) seizeFromContainer = true;
        if (harmPet == null) harmPet = true;
        if (entomb == null) entomb = true;
        if (maxPerPlayerPerDay == null) maxPerPlayerPerDay = 1;
        if (respawnGraceSeconds == null) respawnGraceSeconds = 60;
    }

    public static RetaliationSettings defaults() {
        return new RetaliationSettings(null, null, null, null, null, null);
    }

    public static RetaliationSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, RetaliationSettings.class, RetaliationSettings::defaults);
    }

    public static RetaliationSettings active() {
        return active;
    }

    public static void activate(RetaliationSettings settings) {
        active = settings;
    }

    /** Whether the named action is switched on. */
    public boolean allows(String action) {
        return switch (action) {
            case "hunt_player" -> huntPlayer;
            case "seize_from_container" -> seizeFromContainer;
            case "harm_pet" -> harmPet;
            case "entomb" -> entomb;
            default -> false;
        };
    }

    @Override
    public void validate() {
        if (maxPerPlayerPerDay < 0 || maxPerPlayerPerDay > 20) throw new IllegalArgumentException("maxPerPlayerPerDay must be 0-20");
        if (respawnGraceSeconds < 0 || respawnGraceSeconds > 600) throw new IllegalArgumentException("respawnGraceSeconds must be 0-600");
    }
}
