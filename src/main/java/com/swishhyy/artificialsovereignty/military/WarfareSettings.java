package com.swishhyy.artificialsovereignty.military;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned war rules in config/artificial-sovereignty/warfare.json, on top of config.json's
 * allowKingWarfare and allowPlayerHostility. Destruction, plunder and friendly fire default to off;
 * missing components take their defaults so older or partial files keep loading.
 *
 * @param friendlyFire           true lets blows, arrows and splash potions hurt the attacker's own kingdom and allies
 *                               (archers no longer hold fire for them); false cancels such damage
 * @param allowWarDestruction    the raze primitive may break blocks inside the claim of a King we declared war on
 * @param allowWarPlunder        the plunder primitive may take items from containers in such a claim
 * @param allowCapture           the capture primitive may lead a beaten enemy citizen away as a prisoner
 * @param allowTerritoryTransfer accepted accords may cede claim areas between kingdoms
 */
public record WarfareSettings(Boolean friendlyFire, Boolean allowWarDestruction, Boolean allowWarPlunder,
                              Boolean allowCapture, Boolean allowTerritoryTransfer) implements SettingsFile.Validated {
    public static final String FILE_NAME = "rules/warfare.json";

    // shortcut: one process-wide value set by the game on load/reload, as PlayerSettings does; actions have no game access.
    private static volatile WarfareSettings active = defaults();

    public WarfareSettings {
        if (friendlyFire == null) friendlyFire = false;
        if (allowWarDestruction == null) allowWarDestruction = false;
        if (allowWarPlunder == null) allowWarPlunder = false;
        if (allowCapture == null) allowCapture = true;
        if (allowTerritoryTransfer == null) allowTerritoryTransfer = true;
    }

    public static WarfareSettings defaults() {
        return new WarfareSettings(null, null, null, null, null);
    }

    public static WarfareSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, WarfareSettings.class, WarfareSettings::defaults);
    }

    public static WarfareSettings active() {
        return active;
    }

    public static void activate(WarfareSettings settings) {
        settings.validate();
        active = settings;
    }

    @Override public void validate() {
        // Every component is a switch; the compact constructor already filled missing ones.
    }
}
