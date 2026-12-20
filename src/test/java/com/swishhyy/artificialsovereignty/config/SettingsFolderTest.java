package com.swishhyy.artificialsovereignty.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class SettingsFolderTest {
    @Test void anOldFlatFileMovesIntoItsFolderButNeverOverwrites(@TempDir Path directory) throws Exception {
        Files.writeString(directory.resolve("memory.json"), "{\"detailedMegabytes\": 50}");
        SettingsFile.moveIntoFolder(directory, "server/memory.json");
        assertEquals("{\"detailedMegabytes\": 50}", Files.readString(directory.resolve("server/memory.json")));
        assertFalse(Files.exists(directory.resolve("memory.json")));

        Files.writeString(directory.resolve("memory.json"), "stale");
        SettingsFile.moveIntoFolder(directory, "server/memory.json");
        assertEquals("{\"detailedMegabytes\": 50}", Files.readString(directory.resolve("server/memory.json")), "the folder copy wins");
        assertTrue(Files.exists(directory.resolve("memory.json")), "and the flat file is left alone");

        SettingsFile.moveIntoFolder(directory, "config.json"); // top-level files are never moved
        assertFalse(Files.exists(directory.resolve("config.json")));
    }
}
