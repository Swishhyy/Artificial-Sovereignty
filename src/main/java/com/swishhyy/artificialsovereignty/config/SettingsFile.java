package com.swishhyy.artificialsovereignty.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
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
 */
public final class SettingsFile {
    /** Settings types throw IllegalArgumentException from validate() for unusable values. */
    public interface Validated {
        void validate();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private SettingsFile() {}

    public static <T extends Validated> T load(Path directory, String fileName, Class<T> type, Supplier<T> defaults) {
        Path file = directory.resolve(fileName);
        try {
            if (Files.notExists(file)) {
                T created = defaults.get();
                write(file, created);
                return created;
            }
            T loaded = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), type);
            if (loaded == null) throw new IllegalArgumentException("Empty settings");
            loaded.validate();
            return loaded;
        } catch (IOException | JsonParseException | IllegalArgumentException exception) {
            throw new IllegalStateException("Cannot load " + file + "; fix it or delete it to regenerate defaults.", exception);
        }
    }

    public static <T extends Validated> void save(Path directory, String fileName, T settings) throws IOException {
        settings.validate();
        write(directory.resolve(fileName), settings);
    }

    private static void write(Path file, Object settings) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(settings) + "\n", StandardCharsets.UTF_8);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
