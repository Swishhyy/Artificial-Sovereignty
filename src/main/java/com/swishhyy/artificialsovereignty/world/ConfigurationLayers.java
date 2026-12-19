package com.swishhyy.artificialsovereignty.world;

import com.google.gson.JsonParseException;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.config.KingOverrides;
import com.swishhyy.artificialsovereignty.config.SettingsFile;
import com.swishhyy.artificialsovereignty.config.WorldAccessSettings;
import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
import java.nio.file.Path;

/**
 * The settings files beyond the original set (governance, per-King overrides, world access) and the
 * per-world settings layer. Loading and applying are separate so a reload validates every file
 * before any takes effect.
 */
final class ConfigurationLayers {
    /** Loaded, validated settings that are applied together. */
    record Extras(GovernanceSettings governance, KingOverrides overrides, WorldAccessSettings access) {}

    private ConfigurationLayers() {}

    /** Loads the extra files; per-King overrides are checked against the global files they modify. */
    static Extras loadExtras(Path directory, SuccessionSettings succession, PlayerSettings players) {
        var governance = SettingsFile.load(directory, GovernanceSettings.FILE, GovernanceSettings.class, GovernanceSettings::defaults);
        var overrides = KingOverrides.load(directory);
        try {
            overrides.check(KingOverrides.SUCCESSION, succession, SuccessionSettings.class);
            overrides.check(KingOverrides.PLAYERS, players, PlayerSettings.class);
        } catch (IllegalArgumentException | JsonParseException invalid) {
            throw new IllegalStateException("Invalid " + SettingsFile.source(directory, KingOverrides.FILE_NAME) + ": "
                + SettingsFile.reason(invalid), invalid);
        }
        return new Extras(governance, overrides, WorldAccessSettings.load(directory));
    }

    static void activateExtras(Extras extras, PlayerPolicies policies) {
        policies.governance(extras.governance());
        KingOverrides.activate(extras.overrides());
        WorldAccessSettings.activate(extras.access());
    }

    /**
     * Uses the world's own settings directory and reloads, so files there replace the global ones for
     * this world. If they are invalid, the previous settings stay in force and the error is logged;
     * fixing the files and running /sovereignty reload applies them.
     */
    static void enterWorld(SovereigntyGame game, Path worldRoot) {
        Path directory = worldRoot.resolve(SettingsFile.WORLD_DIRECTORY);
        SettingsFile.useWorldDirectory(directory);
        try {
            game.reloadConfiguration();
        } catch (RuntimeException invalid) {
            ArtificialSovereignty.LOGGER.error("Artificial Sovereignty settings for this world are invalid; previous settings kept: {}",
                describe(invalid), invalid);
        }
    }

    /** One line naming the file and the problem, for chat and logs. */
    static String describe(RuntimeException failure) {
        return failure.getMessage() == null ? SettingsFile.reason(failure) : failure.getMessage();
    }

    /** The next world starts from the global files until it applies its own layer. */
    static void leaveWorld() {
        SettingsFile.useWorldDirectory(null);
    }
}
