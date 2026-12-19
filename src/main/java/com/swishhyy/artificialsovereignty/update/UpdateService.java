package com.swishhyy.artificialsovereignty.update;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ModOrigin;

/**
 * Opt-in updater for this mod's own jar. All network and file work runs on one daemon thread, so neither
 * game start nor the server thread ever waits on GitHub. Every result is also written to the log.
 */
public final class UpdateService {
    private static final int MAX_NOTES = 600;
    private static final int MAX_FIELD = 80;
    private static volatile UpdateService instance;

    private final Path configDirectory;
    private final UpdateStaging staging;
    private final SemanticVersion running;
    private final String minecraftVersion;
    private final Optional<Path> currentJar;
    private final ReleaseFetcher fetcher = new ReleaseFetcher();
    private final AtomicBoolean replacementScheduled = new AtomicBoolean();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "artificial-sovereignty-updater");
        thread.setDaemon(true);
        return thread;
    });
    private volatile ReleaseSelector.Candidate available;
    private volatile String status = "No update check has run.";

    private UpdateService(Path configDirectory, Path gameDirectory, SemanticVersion running, String minecraftVersion, Optional<Path> currentJar) {
        this.configDirectory = configDirectory;
        this.staging = new UpdateStaging(gameDirectory);
        this.running = running;
        this.minecraftVersion = minecraftVersion;
        this.currentJar = currentJar;
    }

    /** Called from mod initialisation; returns at once. */
    public static void install(Path configDirectory) {
        FabricLoader loader = FabricLoader.getInstance();
        Version version = loader.getModContainer(ArtificialSovereignty.MOD_ID).orElseThrow().getMetadata().getVersion();
        String minecraft = loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        if (!(version instanceof SemanticVersion semantic)) {
            ArtificialSovereignty.LOGGER.warn("Updater off: mod version {} is not semantic", version.getFriendlyString());
            return;
        }
        UpdateService service = new UpdateService(configDirectory, loader.getGameDir(), semantic, minecraft, runningJar(loader));
        instance = service;
        UpdateSettings settings = service.settings();
        if (settings.enabled()) service.worker.execute(() -> service.onStartup(settings));
    }

    /** The installed service, or empty in a development run whose version is not semantic. */
    public static Optional<UpdateService> get() {
        return Optional.ofNullable(instance);
    }

    /** A one-line notice of a newer release, or empty when there is nothing to tell the player. */
    public Optional<String> notice() {
        ReleaseSelector.Candidate candidate = available;
        return candidate == null ? Optional.empty()
            : Optional.of("Artificial Sovereignty " + clean(candidate.version(), MAX_FIELD) + " is available (running "
                + running.getFriendlyString() + "). An operator can run /sovereignty update status.");
    }

    public String status() {
        StringBuilder text = new StringBuilder("Updater ").append(settings().enabled() ? "enabled" : "disabled (updates.json)")
            .append(". Running ").append(running.getFriendlyString()).append(" on Minecraft ").append(minecraftVersion).append(". ")
            .append(status).append(releaseNotes());
        if (replacementScheduled.get()) text.append("\nReplacement is scheduled for when the game stops.");
        return text.toString();
    }

    /** The available release's tag and cleaned notes, shown with every reply that could lead to applying it. */
    private String releaseNotes() {
        ReleaseSelector.Candidate candidate = available;
        return candidate == null ? "" : "\nRelease " + clean(candidate.rawTag(), MAX_FIELD) + " notes:\n" + clean(candidate.notes(), MAX_NOTES);
    }

    public CompletableFuture<String> check() {
        return run(this::checkNow);
    }

    public CompletableFuture<String> download() {
        return run(() -> {
            if (available == null) {
                String checked = checkNow();
                if (available == null) return checked;
            }
            return downloadNow();
        });
    }

    public CompletableFuture<String> apply() {
        return run(this::scheduleReplacement);
    }

    private CompletableFuture<String> run(Work work) {
        if (!settings().enabled())
            return CompletableFuture.completedFuture("Updater is disabled. Set \"enabled\": true in config/artificial-sovereignty/"
                + UpdateSettings.FILE_NAME + ".");
        return CompletableFuture.supplyAsync(() -> {
            try {
                return record(work.run());
            } catch (IOException | RuntimeException failure) {
                ArtificialSovereignty.LOGGER.warn("Update step failed", failure);
                return record("Update step failed: " + clean(failure.getMessage(), MAX_NOTES));
            }
        }, worker);
    }

    private interface Work {
        String run() throws IOException;
    }

    private void onStartup(UpdateSettings settings) {
        try {
            Optional<UpdateStaging.Staged> staged = staging.staged();
            if (staged.isPresent() && compare(staged.get().version()) <= 0) {
                Files.delete(staged.get().jar());
                record("Removed staged " + staged.get().version() + ": it is not newer than the running version.");
            } else if (staged.isPresent()) {
                record(settings.autoInstall() ? scheduleReplacement()
                    : "Update " + staged.get().version() + " is staged at " + staged.get().jar()
                        + ". Run /sovereignty update apply, or stop the game and replace the mod jar with it.");
            }
            if (!settings.checkOnStartup()) return;
            record(checkNow());
            if (settings.autoInstall() && available != null && !replacementScheduled.get()) {
                record(downloadNow());
                record(scheduleReplacement());
            }
        } catch (IOException | RuntimeException failure) {
            ArtificialSovereignty.LOGGER.warn("Startup update check failed; the game continues normally", failure);
            record("Startup update check failed: " + clean(failure.getMessage(), MAX_NOTES));
        }
    }

    private String checkNow() throws IOException {
        boolean prereleases = settings().includePrereleases();
        String json = fetcher.releasesJson(prereleases ? DownloadHosts.RECENT_RELEASES : DownloadHosts.LATEST_RELEASE);
        List<GitHubRelease> releases = GitHubRelease.parse(json);
        ReleaseSelector.Selection selection = ReleaseSelector.select(releases, running, minecraftVersion, prereleases);
        available = selection.candidate().orElse(null);
        return clean(selection.explanation(), MAX_NOTES) + releaseNotes();
    }

    private String downloadNow() throws IOException {
        ReleaseSelector.Candidate candidate = available;
        if (candidate == null) return status;
        if (replacementScheduled.get()) return "A replacement is already scheduled; restart before downloading another update.";
        String checksum = candidate.checksum().isPresent()
            ? UpdateJarValidator.parseChecksum(fetcher.smallAsset(candidate.checksum().get().url())) : null;
        Path part = staging.downloadTarget(candidate.tag().jarName());
        try {
            fetcher.download(candidate.jar().url(), part);
            UpdateJarValidator.validate(part, candidate.version(), checksum);
            UpdateStaging.Staged staged = staging.stage(part, candidate.tag().jarName(), candidate.version());
            return "Downloaded and validated " + staged.jar().getFileName() + (checksum == null ? " (no published checksum)" : " (SHA-256 verified)")
                + " into " + staging.directory() + ". Run /sovereignty update apply to install it when the game stops." + releaseNotes();
        } finally {
            Files.deleteIfExists(part);
        }
    }

    private String scheduleReplacement() throws IOException {
        if (currentJar.isEmpty()) return "Cannot apply here: the mod is not running from a jar file (development run).";
        Optional<UpdateStaging.Staged> found = staging.staged();
        if (found.isEmpty()) return "No staged update. Run /sovereignty update download first.";
        UpdateStaging.Staged staged = found.get();
        if (compare(staged.version()) <= 0) return "Staged " + staged.version() + " is not newer than the running version; nothing to apply.";
        UpdateJarValidator.validate(staged.jar(), staged.version(), null);
        if (!replacementScheduled.compareAndSet(false, true)) return "Replacement is already scheduled for when the game stops.";
        Path jar = currentJar.get();
        Path backup = staging.backup(jar);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            UpdateStaging.Outcome outcome = staging.replace(jar, staged.jar(), backup);
            // The logger may already be shut down here, so report on the standard streams as well.
            if (outcome.replaced()) System.out.println("[artificial-sovereignty] Installed update " + staged.version() + ". " + outcome.instructions());
            else System.err.println("[artificial-sovereignty] Update not installed automatically. " + outcome.instructions());
        }, "artificial-sovereignty-update-install"));
        return "Version " + staged.version() + " will replace " + jar.getFileName() + " when the game stops (backup: " + backup
            + "). If that fails, " + staging.directory().resolve(UpdateStaging.INSTRUCTIONS) + " gives the manual steps.";
    }

    private int compare(String version) throws IOException {
        try {
            return SemanticVersion.parse(version).compareTo(running);
        } catch (VersionParsingException exception) {
            throw new IOException("Staged version " + clean(version, MAX_FIELD) + " is not semantic", exception);
        }
    }

    private String record(String message) {
        status = message;
        ArtificialSovereignty.LOGGER.info("[updater] {}", message);
        return message;
    }

    private UpdateSettings settings() {
        try {
            return UpdateSettings.load(configDirectory);
        } catch (IllegalStateException invalid) {
            ArtificialSovereignty.LOGGER.warn("Updater disabled: {}", invalid.getMessage());
            return UpdateSettings.defaults();
        }
    }

    private static Optional<Path> runningJar(FabricLoader loader) {
        ModContainer mod = loader.getModContainer(ArtificialSovereignty.MOD_ID).orElseThrow();
        ModOrigin origin = mod.getOrigin();
        if (origin.getKind() != ModOrigin.Kind.PATH || origin.getPaths().size() != 1) return Optional.empty();
        Path path = origin.getPaths().getFirst();
        return Files.isRegularFile(path) && path.getFileName().toString().endsWith(".jar") ? Optional.of(path) : Optional.empty();
    }

    /** Release text is untrusted: drop control characters (keeping newlines) and bound the length. */
    public static String clean(String text, int max) {
        if (text == null) return "";
        String printable = text.replace("\r\n", "\n").replaceAll("[\\p{Cntrl}&&[^\n]]", "").replaceAll("\\u00a7.?", "");
        return printable.length() > max ? printable.substring(0, max) + "..." : printable;
    }
}
