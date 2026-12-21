package com.swishhyy.artificialsovereignty.config;

import java.nio.file.Path;
import java.util.List;

/**
 * Dimension permissions in config/artificial-sovereignty/world-access.json. An empty
 * {@code allowedDimensions} list allows every dimension. Otherwise Kingdoms may only edit blocks in,
 * and send citizens through nether portals into, the listed dimensions. {@code wildernessTrees} (default true) lets citizens
 * fell trees on land no kingdom claims, as a player could; protected areas and other claims still forbid it.
 * {@code wildernessPaths} (default true) likewise lets a blocked traveller dig natural ground and bridge or pillar there.
 */
public record WorldAccessSettings(List<String> allowedDimensions, Boolean wildernessTrees, Boolean wildernessPaths) implements SettingsFile.Validated {
    public static final String FILE_NAME = "rules/world-access.json";
    private static final int MAX_DIMENSIONS = 64;
    private static final String DIMENSION_ID = "[a-z0-9_.-]+:[a-z0-9_./-]+";
    // shortcut: process-wide like PlayerSettings.active(); world actions have no game access.
    private static volatile WorldAccessSettings active = defaults();

    public WorldAccessSettings {
        // Not List.copyOf: a null entry must reach validate() and be reported, not fail inside Gson.
        allowedDimensions = allowedDimensions == null ? List.of() : java.util.Collections.unmodifiableList(new java.util.ArrayList<>(allowedDimensions));
        if (wildernessTrees == null) wildernessTrees = true; // files written before the setting existed
        if (wildernessPaths == null) wildernessPaths = true;
    }

    public WorldAccessSettings(List<String> allowedDimensions) {
        this(allowedDimensions, null, null);
    }

    public static WorldAccessSettings defaults() {
        return new WorldAccessSettings(List.of());
    }

    public static WorldAccessSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, WorldAccessSettings.class, WorldAccessSettings::defaults);
    }

    public static WorldAccessSettings active() {
        return active;
    }

    public static void activate(WorldAccessSettings settings) {
        active = settings;
    }

    public boolean allows(String dimension) {
        return allowedDimensions.isEmpty() || allowedDimensions.contains(dimension);
    }

    @Override public void validate() {
        if (allowedDimensions.size() > MAX_DIMENSIONS)
            throw new IllegalArgumentException("allowedDimensions may list at most " + MAX_DIMENSIONS + " dimensions");
        for (String dimension : allowedDimensions)
            if (dimension == null || !dimension.matches(DIMENSION_ID))
                throw new IllegalArgumentException("allowedDimensions entries must be namespaced IDs such as minecraft:overworld");
    }
}
