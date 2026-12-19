package com.swishhyy.artificialsovereignty.update;

import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.SemanticVersion;

/**
 * Picks the newest installable release: published, a {@link ReleaseTag} for this Minecraft version, newer
 * than the running mod, with exactly one {@code artificial-sovereignty-<version>.jar} asset from the
 * official repository within the size cap.
 */
public final class ReleaseSelector {
    private ReleaseSelector() {}

    public record Candidate(ReleaseTag tag, String rawTag, String notes, GitHubRelease.Asset jar, Optional<GitHubRelease.Asset> checksum) {
        public String version() {
            return tag.modVersion().getFriendlyString();
        }
    }

    /** A candidate, or an explanation (safe to show) of why there is none. */
    public record Selection(Optional<Candidate> candidate, String explanation) {}

    public static Selection select(List<GitHubRelease> releases, SemanticVersion running, String minecraftVersion,
                                   boolean includePrereleases) {
        Candidate best = null;
        String reason = null; // the newest skipped release explains best why nothing qualified
        for (GitHubRelease release : releases) {
            if (release.draft() || (release.prerelease() && !includePrereleases)) continue;
            Optional<ReleaseTag> parsed = ReleaseTag.parse(release.tag());
            if (parsed.isEmpty()) { if (reason == null) reason = "A release tag does not follow v<version>+mc<minecraft>."; continue; }
            ReleaseTag tag = parsed.get();
            if (!tag.suits(minecraftVersion)) {
                if (reason == null) reason = "Newest release targets Minecraft " + tag.minecraftVersion() + ", not " + minecraftVersion + ".";
                continue;
            }
            if (tag.modVersion().compareTo(running) <= 0) {
                if (reason == null) reason = "Up to date (" + running.getFriendlyString() + ").";
                continue;
            }
            Optional<GitHubRelease.Asset> jar = only(release, tag.jarName());
            if (jar.isEmpty() || !DownloadHosts.isOfficialAsset(jar.get().url()) || jar.get().size() > UpdateLimits.MAX_JAR_BYTES) {
                if (reason == null) reason = "Release " + tag.modVersion().getFriendlyString() + " has no usable " + tag.jarName() + " asset.";
                continue;
            }
            Optional<GitHubRelease.Asset> checksum = only(release, tag.checksumName())
                .filter(asset -> DownloadHosts.isOfficialAsset(asset.url()));
            if (best == null || tag.modVersion().compareTo(best.tag().modVersion()) > 0)
                best = new Candidate(tag, release.tag(), release.notes(), jar.get(), checksum);
        }
        return best == null ? new Selection(Optional.empty(), reason == null ? "No published release found." : reason)
            : new Selection(Optional.of(best), "Version " + best.version() + " is available.");
    }

    private static Optional<GitHubRelease.Asset> only(GitHubRelease release, String name) {
        List<GitHubRelease.Asset> matches = release.assets().stream().filter(asset -> asset.name().equals(name)).toList();
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }
}
