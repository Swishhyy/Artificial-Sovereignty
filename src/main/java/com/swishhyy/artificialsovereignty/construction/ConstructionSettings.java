package com.swishhyy.artificialsovereignty.construction;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Server-owned construction and settlement limits in config/artificial-sovereignty/construction.json.
 * Missing values take defaults so older or partial files keep loading.
 *
 * @param maxOutposts          secondary claims per kingdom, 0 disables outposts
 * @param maxOutpostRadius     largest outpost radius in blocks
 * @param maxOutpostDistance   farthest an outpost centre may be from the main claim centre
 * @param maxScaffoldBlocks    temporary ramp blocks one project may have standing at once, 0 disables scaffolding
 */
public record ConstructionSettings(Integer maxOutposts, Integer maxOutpostRadius, Integer maxOutpostDistance,
                                   Integer maxScaffoldBlocks) implements SettingsFile.Validated {
    public static final String FILE_NAME = "gameplay/construction.json";
    public static final int LIMIT_OUTPOSTS = 8;
    public static final int MIN_OUTPOST_RADIUS = 4;
    public static final int LIMIT_OUTPOST_RADIUS = 64;
    public static final int LIMIT_OUTPOST_DISTANCE = 4096;
    public static final int LIMIT_SCAFFOLD_BLOCKS = 64;

    // shortcut: one process-wide value set by the game on load/reload; claim checks and handlers have no game access.
    private static volatile ConstructionSettings active = defaults();

    public ConstructionSettings {
        if (maxOutposts == null) maxOutposts = 2;
        if (maxOutpostRadius == null) maxOutpostRadius = 24;
        if (maxOutpostDistance == null) maxOutpostDistance = 512;
        if (maxScaffoldBlocks == null) maxScaffoldBlocks = 24;
    }

    public static ConstructionSettings defaults() {
        return new ConstructionSettings(null, null, null, null);
    }

    public static ConstructionSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, ConstructionSettings.class, ConstructionSettings::defaults);
    }

    public static ConstructionSettings active() {
        return active;
    }

    public static void activate(ConstructionSettings settings) {
        settings.validate();
        active = settings;
    }

    @Override
    public void validate() {
        require(maxOutposts >= 0 && maxOutposts <= LIMIT_OUTPOSTS, "maxOutposts must be 0-" + LIMIT_OUTPOSTS);
        require(maxOutpostRadius >= MIN_OUTPOST_RADIUS && maxOutpostRadius <= LIMIT_OUTPOST_RADIUS,
            "maxOutpostRadius must be " + MIN_OUTPOST_RADIUS + "-" + LIMIT_OUTPOST_RADIUS);
        require(maxOutpostDistance >= 16 && maxOutpostDistance <= LIMIT_OUTPOST_DISTANCE, "maxOutpostDistance must be 16-" + LIMIT_OUTPOST_DISTANCE);
        require(maxScaffoldBlocks >= 0 && maxScaffoldBlocks <= LIMIT_SCAFFOLD_BLOCKS, "maxScaffoldBlocks must be 0-" + LIMIT_SCAFFOLD_BLOCKS);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
