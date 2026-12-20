package com.swishhyy.artificialsovereignty.update;

import com.swishhyy.artificialsovereignty.config.SettingsFile;
import java.nio.file.Path;

/**
 * Administrator-owned updater switches in config/artificial-sovereignty/updates.json. The updater is off
 * by default; missing values take their defaults so partial files keep loading.
 *
 * @param enabled            allow any contact with the GitHub Releases API
 * @param checkOnStartup     check once, in the background, when the game starts
 * @param autoInstall        download, stage and schedule the replacement without an operator command
 * @param includePrereleases consider releases GitHub marks as prereleases
 */
public record UpdateSettings(Boolean enabled, Boolean checkOnStartup, Boolean autoInstall, Boolean includePrereleases)
        implements SettingsFile.Validated {
    public static final String FILE_NAME = "server/updates.json";

    public UpdateSettings {
        if (enabled == null) enabled = false;
        if (checkOnStartup == null) checkOnStartup = true;
        if (autoInstall == null) autoInstall = false;
        if (includePrereleases == null) includePrereleases = false;
    }

    public static UpdateSettings defaults() {
        return new UpdateSettings(null, null, null, null);
    }

    public static UpdateSettings load(Path directory) {
        return SettingsFile.load(directory, FILE_NAME, UpdateSettings.class, UpdateSettings::defaults);
    }

    @Override
    public void validate() {
        // Every combination of the four switches is meaningful.
    }
}
