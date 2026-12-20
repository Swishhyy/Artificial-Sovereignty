package com.swishhyy.artificialsovereignty.world.settlement;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned King founding rules in config/artificial-sovereignty/settlement.json. Missing values
 * take their defaults so older or partial files keep loading.
 *
 * @param minKingdomSeparation least distance in blocks between a new King's spawn or chosen site and any other
 *                             kingdom's center (or, while that King still scouts, its spawn point); 0 turns it off
 * @param scoutingDays         in-game days a newly spawned King may scout before its claim is founded where it
 *                             stands (or at its spawn point); 0 founds the claim at the spawn point at once
 * @param scoutRadius          farthest a chosen settlement site may lie from the King's spawn point, in blocks
 */
public record SettlementSettings(Integer minKingdomSeparation, Integer scoutingDays, Integer scoutRadius)
    implements SettingsFile.Validated {
    public static final String FILE_NAME = "gameplay/settlement.json";
    static final int LIMIT_SEPARATION = 4096;
    static final int LIMIT_SCOUTING_DAYS = 7;
    static final int MIN_SCOUT_RADIUS = 16;
    static final int LIMIT_SCOUT_RADIUS = 512;

    // shortcut: one process-wide value set by the game on load/reload, like the other subsystem settings.
    private static volatile SettlementSettings active = defaults();

    public SettlementSettings {
        if (minKingdomSeparation == null) minKingdomSeparation = 256;
        if (scoutingDays == null) scoutingDays = 1;
        if (scoutRadius == null) scoutRadius = 128;
    }

    public static SettlementSettings defaults() {
        return new SettlementSettings(null, null, null);
    }

    public static SettlementSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, SettlementSettings.class, SettlementSettings::defaults);
    }

    public static SettlementSettings active() {
        return active;
    }

    public static void activate(SettlementSettings settings) {
        settings.validate();
        active = settings;
    }

    @Override
    public void validate() {
        if (minKingdomSeparation < 0 || minKingdomSeparation > LIMIT_SEPARATION)
            throw new IllegalArgumentException("minKingdomSeparation must be 0-" + LIMIT_SEPARATION);
        if (scoutingDays < 0 || scoutingDays > LIMIT_SCOUTING_DAYS)
            throw new IllegalArgumentException("scoutingDays must be 0-" + LIMIT_SCOUTING_DAYS);
        if (scoutRadius < MIN_SCOUT_RADIUS || scoutRadius > LIMIT_SCOUT_RADIUS)
            throw new IllegalArgumentException("scoutRadius must be " + MIN_SCOUT_RADIUS + "-" + LIMIT_SCOUT_RADIUS);
    }
}
