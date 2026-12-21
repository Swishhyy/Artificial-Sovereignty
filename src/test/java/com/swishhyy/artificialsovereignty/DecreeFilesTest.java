package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.config.DecreeFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DecreeFilesTest {
    @Test void plainOrdersPassThroughAndFilesAreRead(@TempDir Path config) throws Exception {
        assertEquals("attack now", DecreeFiles.resolve(config, "  attack now "));
        Files.createDirectories(config.resolve(DecreeFiles.FOLDER));
        Files.writeString(config.resolve(DecreeFiles.FOLDER).resolve("war.txt"), "Conquer king_3.\n1) Build.\n\n2) Raid.");
        assertEquals("Conquer king_3. 1) Build. 2) Raid.", DecreeFiles.resolve(config, "file:war"));
    }

    @Test void namesCannotLeaveTheFolderAndLimitsHold(@TempDir Path config) throws Exception {
        assertThrows(IllegalArgumentException.class, () -> DecreeFiles.resolve(config, "file:../config"));
        assertThrows(IllegalArgumentException.class, () -> DecreeFiles.resolve(config, "file:missing"));
        Files.createDirectories(config.resolve(DecreeFiles.FOLDER));
        Files.writeString(config.resolve(DecreeFiles.FOLDER).resolve("long.txt"), "x".repeat(DecreeFiles.MAX_CHARS + 1));
        assertThrows(IllegalArgumentException.class, () -> DecreeFiles.resolve(config, "file:long"));
    }
}
