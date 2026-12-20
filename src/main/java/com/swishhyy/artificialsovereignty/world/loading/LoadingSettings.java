package com.swishhyy.artificialsovereignty.world.loading;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned chunk loading in config/artificial-sovereignty/loading.json, so kingdoms keep living with nobody nearby.
 * Radii count chunks around the centre chunk that stay fully simulated; 0 turns that part off.
 *
 * @param claimChunks chunks kept simulated around each founded claim's centre
 * @param bodyChunks  chunks kept simulated around each loaded King and citizen, like a small player view
 */
public record LoadingSettings(Integer claimChunks, Integer bodyChunks) implements SettingsFile.Validated {
    public static final String FILE_NAME = "server/loading.json";
    static final int MAX_CLAIM_CHUNKS = 8;
    static final int MAX_BODY_CHUNKS = 4;

    // shortcut: one process-wide value set by the game on load/reload, like the other subsystem settings.
    private static volatile LoadingSettings active = defaults();

    public LoadingSettings {
        if (claimChunks == null) claimChunks = 2;
        if (bodyChunks == null) bodyChunks = 1;
    }

    public static LoadingSettings defaults() {
        return new LoadingSettings(null, null);
    }

    public static LoadingSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, LoadingSettings.class, LoadingSettings::defaults);
    }

    public static LoadingSettings active() {
        return active;
    }

    public static void activate(LoadingSettings settings) {
        settings.validate();
        active = settings;
    }

    @Override
    public void validate() {
        if (claimChunks < 0 || claimChunks > MAX_CLAIM_CHUNKS)
            throw new IllegalArgumentException("loading.claimChunks must be 0-" + MAX_CLAIM_CHUNKS);
        if (bodyChunks < 0 || bodyChunks > MAX_BODY_CHUNKS)
            throw new IllegalArgumentException("loading.bodyChunks must be 0-" + MAX_BODY_CHUNKS);
    }
}
