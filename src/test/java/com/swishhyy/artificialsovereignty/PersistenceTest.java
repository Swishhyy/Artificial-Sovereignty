package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.llm.KingPrompt;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class PersistenceTest {
    private static Map<String, KingdomState> kingdom(String objective) {
        var state = new KingdomState();
        state.objective = objective;
        state.kingUuid = "00000000-0000-0000-0000-000000000001";
        var map = new HashMap<String, KingdomState>();
        map.put("king_1", state);
        return map;
    }

    @Test void legacyBareMapSaveStillLoads(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        Files.writeString(file, "{\"king_1\":{\"objective\":\"legacy\",\"generation\":3}}");
        var loaded = WorldStateStore.load(file, 0);
        assertNull(loaded.recovery());
        assertEquals("legacy", loaded.kingdoms().get("king_1").objective);
        assertEquals(3, loaded.kingdoms().get("king_1").generation);
    }

    @Test void savesVersionedEnvelopeAndRoundTrips(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        WorldStateStore.save(file, kingdom("first"), 1_000);
        assertTrue(Files.readString(file).contains("\"formatVersion\": " + WorldStateStore.FORMAT_VERSION));
        assertEquals("first", WorldStateStore.load(file, 2_000).kingdoms().get("king_1").objective);
    }

    @Test void corruptSaveIsPreservedAndNewestGoodBackupRestored(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        WorldStateStore.save(file, kingdom("old"), 0);
        WorldStateStore.save(file, kingdom("middle"), 10 * 60_000L);    // backs up "old"
        WorldStateStore.save(file, kingdom("latest"), 20 * 60_000L);    // backs up "middle"
        Files.writeString(file, "{ truncated");
        var loaded = WorldStateStore.load(file, 30 * 60_000L);
        assertEquals("middle", loaded.kingdoms().get("king_1").objective);
        assertNotNull(loaded.recovery());
        assertTrue(Files.exists(directory.resolve("artificial-sovereignty.json.corrupt-" + 30 * 60_000L)));
        assertFalse(Files.exists(file), "corrupt file must not be rotated into backups on the next save");
    }

    @Test void corruptSaveWithoutBackupIsNeverReplaced(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        Files.writeString(file, "not json");
        assertThrows(java.io.IOException.class, () -> WorldStateStore.load(file, 5));
        assertEquals("not json", Files.readString(file));
    }

    @Test void newerFormatIsRefusedWithoutFallingBackToOlderBackups(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        WorldStateStore.save(file, kingdom("old"), 0);
        WorldStateStore.save(file, kingdom("new"), 10 * 60_000L);
        Files.writeString(file, "{\"formatVersion\":999,\"kingdoms\":{}}");
        assertThrows(WorldStateStore.UnsupportedFormatException.class, () -> WorldStateStore.load(file, 1));
        assertTrue(Files.readString(file).contains("999"));
    }

    @Test void backupsRotateAtIntervalsAndAreBounded(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        for (int i = 0; i < 30; i++) WorldStateStore.save(file, kingdom("v" + i), i * 60_000L);
        try (var files = Files.list(directory.resolve("artificial-sovereignty.backups"))) {
            long count = files.count();
            assertTrue(count >= 1 && count <= 8, "backups: " + count);
        }
    }

    @Test void primitiveCatalogDrivesValidationAndPrompt() {
        assertEquals(PrimitiveCatalog.names(), BehaviorMachine.PRIMITIVES);
        String prompt = KingPrompt.system(ModConfiguration.defaults());
        for (String primitive : PrimitiveCatalog.names()) assertTrue(prompt.contains("- " + primitive + ":"), primitive);
        assertFalse(prompt.contains("%s"));
    }

    record SampleSettings(int limit) implements com.swishhyy.artificialsovereignty.config.SettingsFile.Validated {
        public void validate() { if (limit < 1) throw new IllegalArgumentException("limit"); }
    }

    @Test void settingsFilesAreCreatedAndInvalidOnesAreNotReset(@TempDir Path directory) throws Exception {
        var settings = com.swishhyy.artificialsovereignty.config.SettingsFile.load(directory, "sample.json", SampleSettings.class, () -> new SampleSettings(4));
        assertEquals(4, settings.limit());
        Files.writeString(directory.resolve("sample.json"), "{\"limit\":0}");
        assertThrows(IllegalStateException.class, () -> com.swishhyy.artificialsovereignty.config.SettingsFile.load(directory, "sample.json", SampleSettings.class, () -> new SampleSettings(4)));
        assertEquals("{\"limit\":0}", Files.readString(directory.resolve("sample.json")));
    }
}
