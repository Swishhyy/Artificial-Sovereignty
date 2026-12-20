package com.swishhyy.artificialsovereignty.update;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.VersionParsingException;

/**
 * The release tag convention {@code v<modVersion>+mc<minecraftVersion>}, for example {@code v1.2.0+mc26.4}.
 * A tag for {@code mc26.4} suits every 26.4.x game; a tag for {@code mc26.4.1} suits only 26.4.1.
 */
public record ReleaseTag(SemanticVersion modVersion, String minecraftVersion) {
    private static final Pattern TAG = Pattern.compile("v(\\d+(?:\\.\\d+){2,3}(?:-[0-9A-Za-z.-]+)?)\\+mc(\\d+(?:\\.\\d+){1,2})");

    public static Optional<ReleaseTag> parse(String tag) {
        if (tag == null) return Optional.empty();
        Matcher matcher = TAG.matcher(tag);
        if (!matcher.matches()) return Optional.empty();
        try {
            return Optional.of(new ReleaseTag(SemanticVersion.parse(matcher.group(1)), matcher.group(2)));
        } catch (VersionParsingException exception) {
            return Optional.empty();
        }
    }

    public boolean suits(String runningMinecraftVersion) {
        return runningMinecraftVersion.equals(minecraftVersion) || runningMinecraftVersion.startsWith(minecraftVersion + ".");
    }

    /** The only jar name an update may use. Sources and dev jars carry suffixes and never match. */
    public String jarName() {
        return "artificial-sovereignty-" + modVersion.getFriendlyString() + ".jar";
    }

    public String checksumName() {
        return jarName() + ".sha256";
    }
}
