package com.swishhyy.artificialsovereignty.memory;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned memory limits in config/artificial-sovereignty/memory.json.
 *
 * @param detailedMegabytes disk each kingdom's detailed event journal may use; past it the oldest events are folded
 *                          into permanent daily summaries and deleted
 */
public record MemorySettings(Integer detailedMegabytes) implements SettingsFile.Validated {
    public static final String FILE_NAME = "server/memory.json";
    static final int DEFAULT_MEGABYTES = 100;
    static final int MIN_MEGABYTES = 8;
    static final int MAX_MEGABYTES = 4096;

    // shortcut: one process-wide value set by the game on load/reload, like the other subsystem settings.
    private static volatile MemorySettings active = defaults();

    public MemorySettings {
        if (detailedMegabytes == null) detailedMegabytes = DEFAULT_MEGABYTES;
    }

    public static MemorySettings defaults() {
        return new MemorySettings(null);
    }

    public static MemorySettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, MemorySettings.class, MemorySettings::defaults);
    }

    public static MemorySettings active() {
        return active;
    }

    public static void activate(MemorySettings settings) {
        settings.validate();
        active = settings;
    }

    public long detailedBytes() {
        return detailedMegabytes * 1024L * 1024L;
    }

    @Override
    public void validate() {
        if (detailedMegabytes < MIN_MEGABYTES || detailedMegabytes > MAX_MEGABYTES)
            throw new IllegalArgumentException("detailedMegabytes must be " + MIN_MEGABYTES + "-" + MAX_MEGABYTES);
    }
}
