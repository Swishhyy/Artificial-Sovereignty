package com.swishhyy.artificialsovereignty.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Supplier;

/**
 * A subsystem's own settings file under config/artificial-sovereignty/. Missing files are created
 * with defaults; invalid files are never silently reset. Settings records should default missing
 * components in their compact constructors so older files keep loading.
 *
 * <p>Each file carries {@link ConfigVersions#KEY}. An older file is migrated in memory, validated,
 * then backed up as {@code <name>.v<N>.bak} before it is rewritten; a file that fails is left untouched.
 *
 * <p>While a world is running, a file of the same name in its world settings directory
 * ({@code <world>/serverconfig/artificial-sovereignty/}) replaces the global one, and saves go back
 * to whichever file was read. Defaults are only ever generated in the global directory.
 */
public final class SettingsFile {
    /** Settings types throw IllegalArgumentException from validate() for unusable values. */
    public interface Validated {
        void validate();
    }

    /** Where a world's own settings files live, relative to the world folder. */
    public static final String WORLD_DIRECTORY = "serverconfig/artificial-sovereignty";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    // shortcut: one process-wide world layer, set by the game when a world starts; a server runs one world at a time.
    private static volatile Path worldDirectory;

    private SettingsFile() {}

    /** Uses {@code directory} as the world layer from now on, or none when null. */
    public static void useWorldDirectory(Path directory) {
        worldDirectory = directory;
    }

    /** True when the running world replaces {@code fileName} with its own copy. */
    public static boolean worldOverrides(String fileName) {
        Path world = worldDirectory;
        if (world != null) moveIntoFolder(world, fileName);
        return world != null && Files.isRegularFile(world.resolve(fileName));
    }

    /** The file a load or save of {@code fileName} uses: the world's copy when present, else the global one. */
    public static Path source(Path directory, String fileName) {
        moveIntoFolder(directory, fileName);
        return worldOverrides(fileName) ? worldDirectory.resolve(fileName) : directory.resolve(fileName);
    }

    /**
     * Older versions kept every file in one folder; a file now kept in a subfolder (for example
     * {@code server/memory.json}) is moved there from the flat folder the first time it is read. Nothing is overwritten.
     */
    static void moveIntoFolder(Path directory, String fileName) {
        Path file = directory.resolve(fileName);
        Path flat = directory.resolve(file.getFileName().toString());
        if (flat.equals(file) || Files.exists(file) || !Files.isRegularFile(flat)) return;
        try {
            Files.createDirectories(file.getParent());
            Files.move(flat, file);
            com.swishhyy.artificialsovereignty.ArtificialSovereignty.LOGGER.info("Moved {} to {}", flat, file);
        } catch (IOException moveFailed) {
            com.swishhyy.artificialsovereignty.ArtificialSovereignty.LOGGER.warn("Could not move {} into {}: {}", flat, file.getParent(), moveFailed.toString());
        }
    }

    public static <T extends Validated> T load(Path directory, String fileName, Class<T> type, Supplier<T> defaults) {
        Path file = source(directory, fileName);
        try {
            if (Files.notExists(file)) {
                T created = defaults.get();
                write(file, created);
                return created;
            }
            var migrated = ConfigVersions.migrate(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)));
            // Read from text, not the tree: the tree reader would silently truncate 1.5 into an int field.
            T loaded = GSON.fromJson(GSON.toJson(migrated.tree()), type);
            if (loaded == null) throw new IllegalArgumentException("Empty settings");
            loaded.validate();
            if (migrated.changed()) upgrade(file, migrated);
            return loaded;
        } catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException exception) {
            throw new IllegalStateException("Cannot load " + file + ": " + reason(exception)
                + ". Fix it or delete it to regenerate defaults.", exception);
        }
    }

    public static <T extends Validated> void save(Path directory, String fileName, T settings) throws IOException {
        settings.validate();
        write(source(directory, fileName), settings);
    }

    /** The innermost message of a load failure, for chat and logs. */
    public static String reason(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        String message = cause.getMessage();
        return message == null || message.isBlank() ? cause.getClass().getSimpleName() : message;
    }

    private static void upgrade(Path file, ConfigVersions.Migrated migrated) throws IOException {
        Path backup = file.resolveSibling(file.getFileName() + ".v" + migrated.fromVersion() + ".bak");
        if (Files.notExists(backup)) Files.copy(file, backup);
        writeTree(file, migrated.tree());
    }

    private static void write(Path file, Object settings) throws IOException {
        JsonObject tree = GSON.toJsonTree(settings).getAsJsonObject();
        tree.addProperty(ConfigVersions.KEY, ConfigVersions.CURRENT);
        writeTree(file, tree);
    }

    private static void writeTree(Path file, JsonObject tree) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(tree) + "\n", StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
