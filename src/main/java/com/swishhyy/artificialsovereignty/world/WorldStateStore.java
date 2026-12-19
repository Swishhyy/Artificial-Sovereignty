package com.swishhyy.artificialsovereignty.world;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

/** One file per world; existing state is never overwritten after a failed load. */
final class WorldStateStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private WorldStateStore() {}

    static Map<String, KingdomState> load(Path path) throws IOException {
        if (!Files.exists(path)) return new HashMap<>();
        Map<String, KingdomState> stored = GSON.fromJson(Files.readString(path),
            new TypeToken<Map<String, KingdomState>>() {}.getType());
        if (stored == null || stored.values().stream().anyMatch(java.util.Objects::isNull))
            throw new IOException("Invalid kingdom save");
        return new HashMap<>(stored);
    }

    static void save(Path path, Map<String, KingdomState> kingdoms) throws IOException {
        Files.createDirectories(path.getParent());
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(kingdoms) + "\n");
        try {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
