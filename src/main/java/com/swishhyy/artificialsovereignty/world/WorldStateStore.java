package com.swishhyy.artificialsovereignty.world;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * One versioned file per world plus rotating backups. A file that fails to load is never
 * overwritten: it is preserved beside the original and the newest loadable backup is used.
 */
public final class WorldStateStore {
    public static final int FORMAT_VERSION = 2;
    static final int KEPT_BACKUPS = 8;
    static final long BACKUP_INTERVAL_MILLIS = 5 * 60 * 1000L;
    /** Compact output: saves are machine-read, and pretty printing roughly doubles their size and write time. */
    private static final Gson GSON = new Gson();
    private static final java.lang.reflect.Type KINGDOMS = new TypeToken<Map<String, KingdomState>>() {}.getType();

    private WorldStateStore() {}

    /** Loaded kingdoms, plus a human-readable recovery note when a backup had to be used. */
    public record Loaded(Map<String, KingdomState> kingdoms, String recovery) {}

    /** Thrown for a save written by a newer mod version; older backups must not replace it. */
    public static final class UnsupportedFormatException extends IOException {
        UnsupportedFormatException(String message) { super(message); }
    }

    public static Loaded load(Path path, long nowMillis) throws IOException {
        List<Path> backups = backups(path);
        if (!Files.exists(path)) {
            if (backups.isEmpty()) return new Loaded(new HashMap<>(), null);
            return restore(path, backups, "state file missing while backups exist");
        }
        try {
            return new Loaded(parse(Files.readString(path)), null);
        } catch (UnsupportedFormatException newer) {
            throw newer;
        } catch (IOException | RuntimeException corrupt) {
            Path preserved = path.resolveSibling(path.getFileName() + ".corrupt-" + nowMillis);
            Files.copy(path, preserved, StandardCopyOption.REPLACE_EXISTING);
            Loaded restored = restore(path, backups, "state file unreadable (" + corrupt.getMessage() + "); preserved as " + preserved.getFileName());
            // Only once a good backup is in hand: otherwise the next save would rotate the corrupt file into the backups.
            Files.delete(path);
            return restored;
        }
    }

    private static Loaded restore(Path path, List<Path> backups, String reason) throws IOException {
        for (Path backup : backups) {
            try {
                var kingdoms = parse(Files.readString(backup));
                return new Loaded(kingdoms, reason + "; restored from backup " + backup.getFileName());
            } catch (UnsupportedFormatException newer) {
                throw newer;
            } catch (IOException | RuntimeException ignored) {
                // Try the next older backup.
            }
        }
        throw new IOException(reason + "; no loadable backup in " + backupDirectory(path));
    }

    static Map<String, KingdomState> parse(String text) throws IOException {
        JsonElement root = JsonParser.parseString(text);
        if (!root.isJsonObject()) throw new IOException("Kingdom save is not a JSON object");
        JsonObject object = root.getAsJsonObject();
        JsonElement kingdoms = object;
        if (object.has("formatVersion")) {
            int version = object.get("formatVersion").getAsInt();
            if (version > FORMAT_VERSION)
                throw new UnsupportedFormatException("Save format " + version + " is newer than supported " + FORMAT_VERSION);
            kingdoms = object.get("kingdoms");
            if (kingdoms == null || !kingdoms.isJsonObject()) throw new IOException("Kingdom save has no kingdoms");
        }
        // Version 1 (no envelope) is the bare kingdom map and loads unchanged.
        Map<String, KingdomState> stored = GSON.fromJson(kingdoms, KINGDOMS);
        if (stored == null || stored.values().stream().anyMatch(Objects::isNull))
            throw new IOException("Invalid kingdom save");
        stored.forEach(com.swishhyy.artificialsovereignty.world.diplomacy.LegacySanctions::migrate);
        return new HashMap<>(stored);
    }

    public static void save(Path path, Map<String, KingdomState> kingdoms, long nowMillis) throws IOException {
        write(path, serialize(kingdoms), nowMillis);
    }

    /** The versioned envelope as text; call on the server thread so the snapshot is consistent. */
    public static String serialize(Map<String, KingdomState> kingdoms) {
        var envelope = new JsonObject();
        envelope.addProperty("formatVersion", FORMAT_VERSION);
        envelope.add("kingdoms", GSON.toJsonTree(kingdoms, KINGDOMS));
        return GSON.toJson(envelope) + "\n";
    }

    /** One kingdom as a JSON tree; call on the server thread. The tree is not shared with the live state. */
    public static JsonElement tree(KingdomState kingdom) {
        return GSON.toJsonTree(kingdom, KingdomState.class);
    }

    /** The versioned envelope around already-built kingdom trees; safe off the server thread if the trees are not mutated. */
    public static String serializeTrees(Map<String, JsonElement> trees) {
        var kingdoms = new JsonObject();
        trees.forEach(kingdoms::add);
        var envelope = new JsonObject();
        envelope.addProperty("formatVersion", FORMAT_VERSION);
        envelope.add("kingdoms", kingdoms);
        return GSON.toJson(envelope) + "\n";
    }

    /** Rotates a backup and atomically replaces the file; safe to call off the server thread. */
    public static void write(Path path, String serialized, long nowMillis) throws IOException {
        Files.createDirectories(path.getParent());
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temporary, serialized);
        if (Files.exists(path)) rotateBackup(path, nowMillis);
        try {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Copies the last good file into the backup folder at most once per interval, keeping the newest few. */
    private static void rotateBackup(Path path, long nowMillis) throws IOException {
        List<Path> existing = backups(path);
        if (!existing.isEmpty() && nowMillis - timestamp(existing.getFirst()) < BACKUP_INTERVAL_MILLIS) return;
        Path directory = backupDirectory(path);
        Files.createDirectories(directory);
        Files.copy(path, directory.resolve(nowMillis + ".json"), StandardCopyOption.REPLACE_EXISTING);
        List<Path> all = backups(path);
        for (Path old : all.subList(Math.min(KEPT_BACKUPS, all.size()), all.size())) Files.deleteIfExists(old);
    }

    static Path backupDirectory(Path path) {
        return path.resolveSibling(path.getFileName().toString().replace(".json", "") + ".backups");
    }

    /** Backups newest first. */
    static List<Path> backups(Path path) throws IOException {
        Path directory = backupDirectory(path);
        if (!Files.isDirectory(directory)) return List.of();
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(file -> file.getFileName().toString().matches("\\d+\\.json"))
                .sorted(Comparator.comparingLong(WorldStateStore::timestamp).reversed()).toList();
        }
    }

    private static long timestamp(Path backup) {
        String name = backup.getFileName().toString();
        return Long.parseLong(name.substring(0, name.length() - ".json".length()));
    }
}
