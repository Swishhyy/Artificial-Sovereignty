package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.update.DownloadHosts;
import com.swishhyy.artificialsovereignty.update.GitHubRelease;
import com.swishhyy.artificialsovereignty.update.ReleaseSelector;
import com.swishhyy.artificialsovereignty.update.ReleaseTag;
import com.swishhyy.artificialsovereignty.update.UpdateJarValidator;
import com.swishhyy.artificialsovereignty.update.UpdateService;
import com.swishhyy.artificialsovereignty.update.UpdateSettings;
import com.swishhyy.artificialsovereignty.update.UpdateStaging;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.VersionParsingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class UpdaterTest {
    private static final String ASSETS = "https://github.com/Swishhyy/Artificial-Sovereignty/releases/download/";
    @TempDir Path temp;

    // --- versions and tags ---

    @Test void tagConventionParsesModAndMinecraftVersions() {
        ReleaseTag tag = ReleaseTag.parse("v1.2.0+mc26.4").orElseThrow();
        assertEquals("1.2.0", tag.modVersion().getFriendlyString());
        assertEquals("26.4", tag.minecraftVersion());
        assertEquals("artificial-sovereignty-1.2.0.jar", tag.jarName());
        assertEquals("1.3.0-beta.1", ReleaseTag.parse("v1.3.0-beta.1+mc26.4.1").orElseThrow().modVersion().getFriendlyString());
        for (String bad : new String[] {"1.2.0+mc26.4", "v1.2.0", "v1.2+mc26.4", "v1.2.0+26.4", "v1.2.0+mc26", "", "v1.2.0+mc26.4 "})
            assertTrue(ReleaseTag.parse(bad).isEmpty(), bad);
    }

    @Test void minecraftCompatibilityCoversPatchReleasesOfTheTaggedVersionOnly() {
        assertTrue(ReleaseTag.parse("v1.0.1+mc26.4").orElseThrow().suits("26.4"));
        // The mod's own four-part version (0.1.0.0) must be accepted and ordered.
        var first = ReleaseTag.parse("v0.1.0.0+mc26.4").orElseThrow().modVersion();
        var next = ReleaseTag.parse("v0.1.0.1+mc26.4").orElseThrow().modVersion();
        assertTrue(next.compareTo(first) > 0);
        assertTrue(ReleaseTag.parse("v0.1.0.0.0+mc26.4").isEmpty());
        assertTrue(ReleaseTag.parse("v1.0.1+mc26.4").orElseThrow().suits("26.4.1"));
        assertFalse(ReleaseTag.parse("v1.0.1+mc26.4").orElseThrow().suits("26.5"));
        assertFalse(ReleaseTag.parse("v1.0.1+mc26.4").orElseThrow().suits("26.40"));
        assertFalse(ReleaseTag.parse("v1.0.1+mc26.4.1").orElseThrow().suits("26.4"));
    }

    @Test void semanticComparisonOrdersPrereleasesBeforeReleases() throws VersionParsingException {
        assertTrue(v("1.10.0").compareTo(v("1.9.0")) > 0);
        assertTrue(v("1.2.0").compareTo(v("1.2.0-beta.2")) > 0);
        assertTrue(v("1.2.0-beta.10").compareTo(v("1.2.0-beta.2")) > 0);
        assertEquals(0, v("1.2.0").compareTo(v("1.2.0")));
    }

    // --- asset selection ---

    @Test void selectsTheNewestCompatibleReleaseWithItsExactJarAndChecksum() throws Exception {
        var releases = List.of(
            release("v1.4.0+mc26.5", false, jar("1.4.0")),
            release("v1.3.0+mc26.4", false, asset("artificial-sovereignty-1.3.0-sources.jar"), asset("artificial-sovereignty-1.3.0-dev.jar"),
                jar("1.3.0"), asset("artificial-sovereignty-1.3.0.jar.sha256")),
            release("v1.2.0+mc26.4", false, jar("1.2.0")));
        var selection = ReleaseSelector.select(releases, v("1.0.0"), "26.4", false);
        var candidate = selection.candidate().orElseThrow();
        assertEquals("1.3.0", candidate.version());
        assertEquals("artificial-sovereignty-1.3.0.jar", candidate.jar().name());
        assertTrue(candidate.checksum().isPresent());
    }

    @Test void explainsWhyNothingQualifies() throws Exception {
        assertTrue(ReleaseSelector.select(List.of(release("v1.0.0+mc26.4", false, jar("1.0.0"))), v("1.0.0"), "26.4", false)
            .explanation().startsWith("Up to date"));
        assertTrue(ReleaseSelector.select(List.of(release("v2.0.0+mc26.5", false, jar("2.0.0"))), v("1.0.0"), "26.4", false)
            .explanation().contains("26.5"));
        var onlySources = ReleaseSelector.select(List.of(release("v2.0.0+mc26.4", false,
            asset("artificial-sovereignty-2.0.0-sources.jar"))), v("1.0.0"), "26.4", false);
        assertTrue(onlySources.candidate().isEmpty());
        assertTrue(onlySources.explanation().contains("no usable"));
    }

    @Test void skipsPrereleasesUnlessIncludedAndAlwaysSkipsDrafts() throws Exception {
        var releases = List.of(release("v2.0.0-beta.1+mc26.4", true, jar("2.0.0-beta.1")));
        assertTrue(ReleaseSelector.select(releases, v("1.0.0"), "26.4", false).candidate().isEmpty());
        assertEquals("2.0.0-beta.1", ReleaseSelector.select(releases, v("1.0.0"), "26.4", true).candidate().orElseThrow().version());
        var draft = List.of(new GitHubRelease("v2.0.0+mc26.4", "", false, true, List.of(jar("2.0.0"))));
        assertTrue(ReleaseSelector.select(draft, v("1.0.0"), "26.4", true).candidate().isEmpty());
    }

    @Test void rejectsAssetsOutsideTheOfficialRepositoryOrOverTheSizeCap() throws Exception {
        var foreign = new GitHubRelease.Asset("artificial-sovereignty-2.0.0.jar",
            "https://github.com/someone/fork/releases/download/v2.0.0+mc26.4/artificial-sovereignty-2.0.0.jar", 1000);
        var huge = new GitHubRelease.Asset("artificial-sovereignty-2.0.0.jar", ASSETS + "x/artificial-sovereignty-2.0.0.jar", 1L << 40);
        for (var bad : List.of(foreign, huge))
            assertTrue(ReleaseSelector.select(List.of(new GitHubRelease("v2.0.0+mc26.4", "", false, false, List.of(bad))),
                v("1.0.0"), "26.4", false).candidate().isEmpty());
    }

    @Test void parsesTheLatestObjectAndTheListArray() {
        String one = "{\"tag_name\":\"v1.1.0+mc26.4\",\"body\":\"Notes\",\"prerelease\":false,\"draft\":false,"
            + "\"assets\":[{\"name\":\"artificial-sovereignty-1.1.0.jar\",\"browser_download_url\":\"" + ASSETS + "a.jar\",\"size\":5}]}";
        var single = GitHubRelease.parse(one);
        assertEquals(1, single.size());
        assertEquals("Notes", single.getFirst().notes());
        assertEquals(5, single.getFirst().assets().getFirst().size());
        assertEquals(2, GitHubRelease.parse("[" + one + "," + one + "]").size());
    }

    // --- host allow-list ---

    @Test void downloadHostsAreAnExactHttpsAllowList() {
        assertTrue(DownloadHosts.isOfficialAsset(ASSETS + "v1.1.0+mc26.4/artificial-sovereignty-1.1.0.jar"));
        assertTrue(DownloadHosts.isAllowedDownload(URI.create("https://release-assets.githubusercontent.com/github-production-release-asset/1/2")));
        assertTrue(DownloadHosts.isAllowedDownload(URI.create("https://objects.githubusercontent.com/x")));
        assertTrue(DownloadHosts.isAllowedApi(DownloadHosts.LATEST_RELEASE));
        for (String bad : List.of("http://github.com/Swishhyy/Artificial-Sovereignty/releases/download/a.jar",
                "https://github.com.evil.com/x", "https://evilgithub.com/x", "https://github.com@evil.com/x",
                "https://evil.com/github.com", "https://github.com:8443/x", "https://GITHUB.COM/x", "ftp://github.com/x"))
            assertFalse(DownloadHosts.isAllowedDownload(URI.create(bad)), bad);
        assertFalse(DownloadHosts.isOfficialAsset("https://github.com/Swishhyy/Artificial-Sovereignty/releases/download/../../evil/x.jar"));
        assertFalse(DownloadHosts.isOfficialAsset("https://github.com/Other/Repo/releases/download/x.jar"));
        assertFalse(DownloadHosts.isOfficialAsset("not a url"));
        assertFalse(DownloadHosts.isAllowedApi(URI.create("https://github.com/repos/x")));
    }

    // --- jar validation ---

    @Test void acceptsAWellFormedJarForTheExpectedVersionAndChecksum() throws IOException {
        Path jar = write(modJar("artificial-sovereignty", "1.1.0"));
        UpdateJarValidator.validate(jar, "1.1.0", null);
        UpdateJarValidator.validate(jar, "1.1.0", UpdateJarValidator.sha256(jar).toUpperCase());
    }

    @Test void rejectsWrongIdVersionChecksumOrStructure() throws IOException {
        Path other = write(modJar("other-mod", "1.1.0"));
        assertThrows(IOException.class, () -> UpdateJarValidator.validate(other, "1.1.0", null));
        Path good = write(modJar("artificial-sovereignty", "1.1.0"));
        assertThrows(IOException.class, () -> UpdateJarValidator.validate(good, "1.2.0", null));
        assertThrows(IOException.class, () -> UpdateJarValidator.validate(good, "1.1.0", "0".repeat(64)));
        Path notZip = write("definitely not a jar".getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> UpdateJarValidator.validate(notZip, "1.1.0", null));
        Path noMetadata = write(zip("readme.txt", "hello"));
        assertThrows(IOException.class, () -> UpdateJarValidator.validate(noMetadata, "1.1.0", null));
        Path badJson = write(zip("fabric.mod.json", "{not json"));
        assertThrows(IOException.class, () -> UpdateJarValidator.validate(badJson, "1.1.0", null));
        byte[] bytes = modJar("artificial-sovereignty", "1.1.0");
        Path truncated = write(java.util.Arrays.copyOf(bytes, bytes.length / 2));
        assertThrows(IOException.class, () -> UpdateJarValidator.validate(truncated, "1.1.0", null));
    }

    @Test void parsesPublishedChecksumFiles() throws IOException {
        String hex = "ab".repeat(32);
        assertEquals(hex, UpdateJarValidator.parseChecksum(hex.toUpperCase() + "  artificial-sovereignty-1.1.0.jar\n"));
        assertThrows(IOException.class, () -> UpdateJarValidator.parseChecksum("not-a-hash file.jar"));
        assertThrows(IOException.class, () -> UpdateJarValidator.parseChecksum(""));
    }

    // --- staging and shutdown replacement ---

    @Test void replacementSwapsTheJarAndKeepsABackup() throws IOException {
        Path mods = Files.createDirectories(temp.resolve("mods"));
        Path current = Files.write(mods.resolve("artificial-sovereignty-1.0.0.jar"), modJar("artificial-sovereignty", "1.0.0"));
        UpdateStaging staging = new UpdateStaging(temp);
        Path download = staging.downloadTarget("artificial-sovereignty-1.1.0.jar");
        Files.write(download, modJar("artificial-sovereignty", "1.1.0"));
        var staged = staging.stage(download, "artificial-sovereignty-1.1.0.jar", "1.1.0");
        assertEquals("1.1.0", staging.staged().orElseThrow().version());
        Path backup = staging.backup(current);
        var outcome = staging.replace(current, staged.jar(), backup);
        assertTrue(outcome.replaced(), outcome.instructions());
        assertFalse(Files.exists(current));
        assertTrue(Files.exists(mods.resolve("artificial-sovereignty-1.1.0.jar")));
        assertTrue(Files.exists(backup));
        assertTrue(staging.staged().isEmpty());
    }

    @Test void replacementNeverLeavesTwoModJarsAndWritesInstructionsOnConflict() throws IOException {
        Path mods = Files.createDirectories(temp.resolve("mods"));
        Path current = Files.write(mods.resolve("artificial-sovereignty-1.0.0.jar"), modJar("artificial-sovereignty", "1.0.0"));
        Files.write(mods.resolve("artificial-sovereignty-1.1.0.jar"), new byte[] {1});
        UpdateStaging staging = new UpdateStaging(temp);
        Path download = staging.downloadTarget("artificial-sovereignty-1.1.0.jar");
        Files.write(download, modJar("artificial-sovereignty", "1.1.0"));
        var staged = staging.stage(download, "artificial-sovereignty-1.1.0.jar", "1.1.0");
        var outcome = staging.replace(current, staged.jar(), staging.backup(current));
        assertFalse(outcome.replaced());
        assertTrue(Files.exists(current), "the running jar stays when the update cannot move in");
        assertTrue(Files.exists(staged.jar()));
        assertTrue(Files.readString(staging.directory().resolve(UpdateStaging.INSTRUCTIONS)).contains(staged.jar().toString()));
    }

    @Test void stagingKeepsOnlyTheNewestDownload() throws IOException {
        UpdateStaging staging = new UpdateStaging(temp);
        for (String version : List.of("1.1.0", "1.2.0")) {
            Path download = staging.downloadTarget("artificial-sovereignty-" + version + ".jar");
            Files.write(download, modJar("artificial-sovereignty", version));
            staging.stage(download, "artificial-sovereignty-" + version + ".jar", version);
        }
        assertEquals("1.2.0", staging.staged().orElseThrow().version());
    }

    // --- settings and untrusted text ---

    @Test void settingsAreOffByDefaultAndPartialFilesKeepDefaults() throws IOException {
        UpdateSettings created = UpdateSettings.load(temp);
        assertFalse(created.enabled());
        assertTrue(created.checkOnStartup());
        assertFalse(created.autoInstall());
        assertFalse(created.includePrereleases());
        Files.writeString(temp.resolve(UpdateSettings.FILE_NAME), "{\"enabled\":true}");
        UpdateSettings partial = UpdateSettings.load(temp);
        assertTrue(partial.enabled());
        assertTrue(partial.checkOnStartup());
    }

    @Test void releaseTextIsStrippedOfControlAndFormattingCodes() {
        assertEquals("ab\nd", UpdateService.clean("a\u0007b\r\n\u00a7cd\u001b", 100));
        assertEquals("abc...", UpdateService.clean("abcdef", 3));
        assertEquals("", UpdateService.clean(null, 3));
    }

    // --- helpers ---

    private static SemanticVersion v(String text) throws VersionParsingException {
        return SemanticVersion.parse(text);
    }

    private static GitHubRelease release(String tag, boolean prerelease, GitHubRelease.Asset... assets) {
        return new GitHubRelease(tag, "notes", prerelease, false, List.of(assets));
    }

    private static GitHubRelease.Asset jar(String version) {
        return asset("artificial-sovereignty-" + version + ".jar");
    }

    private static GitHubRelease.Asset asset(String name) {
        return new GitHubRelease.Asset(name, ASSETS + "tag/" + name, 1000);
    }

    private Path write(byte[] bytes) throws IOException {
        return Files.write(Files.createTempFile(temp, "update", ".jar"), bytes);
    }

    private static byte[] modJar(String id, String version) throws IOException {
        return zip("fabric.mod.json", "{\"schemaVersion\":1,\"id\":\"" + id + "\",\"version\":\"" + version + "\"}");
    }

    private static byte[] zip(String name, String content) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("com/example/Placeholder.class"));
            zip.write(new byte[] {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE});
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }
}
