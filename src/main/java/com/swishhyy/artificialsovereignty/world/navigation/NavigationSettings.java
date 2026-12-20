package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned navigation switches in config/artificial-sovereignty/navigation.json. Building still
 * needs the kingdom's normal edit rights (world edits enabled, own claim, outside protected areas).
 * Missing values take their defaults so older or partial files keep loading.
 *
 * @param allowBuilding      lets citizens place bridge and scaffold blocks from their inventory
 * @param maxBridgeLength    longest bridge one bridge step may build
 * @param maxScaffoldHeight  highest pillar one scaffold step may raise
 * @param allowVehicles      lets citizens place, mount and ride boats, minecarts and tamed horses
 */
public record NavigationSettings(Boolean allowBuilding, Integer maxBridgeLength, Integer maxScaffoldHeight, Boolean allowVehicles)
    implements SettingsFile.Validated {
    public static final String FILE_NAME = "gameplay/navigation.json";
    static final int LIMIT_BRIDGE = 64;
    static final int LIMIT_SCAFFOLD = 32;

    // shortcut: one process-wide value set by the game on load/reload; primitives have no game access.
    private static volatile NavigationSettings active = defaults();

    public NavigationSettings {
        if (allowBuilding == null) allowBuilding = true;
        if (maxBridgeLength == null) maxBridgeLength = 16;
        if (maxScaffoldHeight == null) maxScaffoldHeight = 20;
        if (allowVehicles == null) allowVehicles = true;
    }

    public static NavigationSettings defaults() {
        return new NavigationSettings(null, null, null, null);
    }

    public static NavigationSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, NavigationSettings.class, NavigationSettings::defaults);
    }

    public static NavigationSettings active() {
        return active;
    }

    public static void activate(NavigationSettings settings) {
        settings.validate();
        active = settings;
    }

    @Override
    public void validate() {
        if (maxBridgeLength < 1 || maxBridgeLength > LIMIT_BRIDGE) throw new IllegalArgumentException("maxBridgeLength must be 1-" + LIMIT_BRIDGE);
        if (maxScaffoldHeight < 1 || maxScaffoldHeight > LIMIT_SCAFFOLD) throw new IllegalArgumentException("maxScaffoldHeight must be 1-" + LIMIT_SCAFFOLD);
    }
}
