package com.swishhyy.artificialsovereignty.update;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The {@code <gameDir>/artificial-sovereignty-updates/} folder: at most one staged jar, a backup folder and
 * an instructions file written whenever automatic replacement cannot finish. The running jar cannot be
 * replaced while loaded, so {@link #replace} is meant to run in a JVM shutdown hook.
 */
public final class UpdateStaging {
    public static final String DIRECTORY = "artificial-sovereignty-updates";
    public static final String INSTRUCTIONS = "INSTALL-INSTRUCTIONS.txt";
    private static final String BACKUP_DIRECTORY = "backup";
    private static final String DOWNLOAD_SUFFIX = ".part";
    private static final Pattern STAGED_JAR = Pattern.compile("artificial-sovereignty-(\\d+\\.\\d+\\.\\d+(?:-[0-9A-Za-z.-]+)?)\\.jar");

    private final Path directory;

    public UpdateStaging(Path gameDirectory) {
        this.directory = gameDirectory.resolve(DIRECTORY);
    }

    public record Staged(Path jar, String version) {}

    /** Outcome of a replacement attempt; {@code instructions} is what the administrator must do by hand, or empty. */
    public record Outcome(boolean replaced, String instructions) {}

    public Path directory() {
        return directory;
    }

    public Path downloadTarget(String jarName) throws IOException {
        Files.createDirectories(directory);
        return directory.resolve(jarName + DOWNLOAD_SUFFIX);
    }

    /** Moves a validated download into place and removes any older staged jar. */
    public Staged stage(Path validatedDownload, String jarName, String version) throws IOException {
        for (Staged old : stagedJars()) if (!old.jar().getFileName().toString().equals(jarName)) Files.delete(old.jar());
        Path staged = directory.resolve(jarName);
        Files.move(validatedDownload, staged, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        return new Staged(staged, version);
    }

    public Optional<Staged> staged() throws IOException {
        List<Staged> all = stagedJars();
        return all.size() == 1 ? Optional.of(all.getFirst()) : Optional.empty();
    }

    private List<Staged> stagedJars() throws IOException {
        List<Staged> found = new ArrayList<>();
        if (!Files.isDirectory(directory)) return found;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "artificial-sovereignty-*.jar")) {
            for (Path file : files) {
                Matcher matcher = STAGED_JAR.matcher(file.getFileName().toString());
                if (matcher.matches() && Files.isRegularFile(file)) found.add(new Staged(file, matcher.group(1)));
            }
        }
        return found;
    }

    /** Copies the running jar to backup/ before anything is scheduled. */
    public Path backup(Path currentJar) throws IOException {
        Path backups = directory.resolve(BACKUP_DIRECTORY);
        Files.createDirectories(backups);
        Path copy = backups.resolve(currentJar.getFileName());
        Files.copy(currentJar, copy, StandardCopyOption.REPLACE_EXISTING);
        return copy;
    }

    /**
     * Removes the running jar, then moves the staged jar beside it. Never leaves two copies of the mod in
     * the mods folder: the staged jar moves only after the old one is gone, and the backup is restored if
     * that move fails. Any failure writes {@link #INSTRUCTIONS}.
     */
    public Outcome replace(Path currentJar, Path stagedJar, Path backupCopy) {
        Path target = currentJar.resolveSibling(stagedJar.getFileName());
        String manual = "Stop the game, delete " + currentJar + " (a copy is in " + backupCopy + "), then move "
            + stagedJar + " to " + target + ".";
        if (!target.equals(currentJar) && Files.exists(target))
            return failed(manual, target + " already exists.");
        try {
            Files.delete(currentJar);
        } catch (IOException locked) {
            return failed(manual, "The running jar could not be removed (" + locked.getClass().getSimpleName()
                + "; on Windows the loaded jar usually stays locked until the game exits).");
        }
        try {
            Files.move(stagedJar, target);
        } catch (IOException moveFailed) {
            try {
                Files.copy(backupCopy, currentJar, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException restoreFailed) {
                return failed("Copy " + backupCopy + " back to " + currentJar + " or move " + stagedJar + " to " + target + ".",
                    "The update could not be moved in and the backup could not be restored.");
            }
            return failed(manual, "The staged jar could not be moved into the mods folder; the old jar was restored.");
        }
        try {
            Files.deleteIfExists(directory.resolve(INSTRUCTIONS));
        } catch (IOException stale) {
            return new Outcome(true, "Update installed; remove the stale " + directory.resolve(INSTRUCTIONS) + ".");
        }
        return new Outcome(true, "");
    }

    private Outcome failed(String manual, String reason) {
        String text = reason + System.lineSeparator() + manual + System.lineSeparator();
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve(INSTRUCTIONS), text, StandardCharsets.UTF_8);
        } catch (IOException unwritable) {
            return new Outcome(false, text + "(Could not write " + INSTRUCTIONS + ": " + unwritable.getMessage() + ")");
        }
        return new Outcome(false, text);
    }
}
