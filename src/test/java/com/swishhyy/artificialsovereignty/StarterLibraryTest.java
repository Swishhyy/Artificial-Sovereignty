package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.library.Adoption;
import com.swishhyy.artificialsovereignty.library.StarterLibrary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StarterLibraryTest {
    private static final Path SHIPPED = Path.of("src/main/resources/library");

    @Test
    void everyShippedEntryPassesTheChecksAKingsOwnDesignFaces() throws Exception {
        StarterLibrary library = StarterLibrary.load(SHIPPED);
        long jobFiles, buildingFiles;
        try (var jobs = Files.list(SHIPPED.resolve("jobs")); var buildings = Files.list(SHIPPED.resolve("buildings"))) {
            jobFiles = jobs.count();
            buildingFiles = buildings.count();
        }
        assertEquals(jobFiles, library.jobs().size(), "a shipped job failed validation (see the log)");
        assertEquals(buildingFiles, library.buildings().size(), "a shipped building failed validation (see the log)");
        assertEquals(12, library.jobs().size());
        assertEquals(5, library.buildings().size());
        for (String entry : Files.readAllLines(SHIPPED.resolve("index.txt")))
            assertTrue(Files.exists(SHIPPED.resolve(entry.strip())), "index lists a missing file " + entry);
        assertTrue(library.catalog().contains("farmer[crop, storage, keep]"));
    }

    @Test
    void adoptionFillsParametersRenamesAndRejectsUnknownValues() {
        StarterLibrary library = StarterLibrary.load(SHIPPED);
        var adopted = Adoption.parse(JsonParser.parseString(
            "{\"farmer\":{\"as\":\"carrot_farmer\",\"crop\":\"carrots\",\"storage\":\"barn\"},\"small_house\":{\"wall\":\"spruce_planks\"}}"), library);
        BehaviorMachine job = adopted.get(0).job();
        assertEquals("carrot_farmer", job.id());
        assertEquals("carrots", job.parametersOrEmpty().get("crop"));
        assertEquals("wheat_seeds,bread", job.parametersOrEmpty().get("keep"));
        assertEquals("spruce_planks", adopted.get(1).building().params().get("wall"));
        assertEquals("small_house", adopted.get(1).building().id());
        var unknown = assertThrows(IllegalArgumentException.class,
            () -> Adoption.parse(JsonParser.parseString("{\"farmer\":{\"colour\":\"red\"}}"), library));
        assertTrue(unknown.getMessage().contains("crop"), unknown.getMessage());
        assertThrows(IllegalArgumentException.class, () -> Adoption.parse(JsonParser.parseString("{\"castle\":{}}"), library));
    }

    @Test
    void anInvalidAdministratorFileIsSkippedAndShippedFilesAreNeverOverwritten(@TempDir Path config) throws Exception {
        Path jobs = config.resolve("library/jobs");
        Files.createDirectories(jobs);
        Files.writeString(jobs.resolve("farmer.json"), "{\"id\":\"farmer\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"teleport\"}}}");
        Files.writeString(jobs.resolve("mine.json"), "{\"id\":\"mine\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"wait\",\"arguments\":{\"ticks\":\"40\"},\"onSuccess\":\"STOP\"}}}");
        StarterLibrary.install(config);
        assertTrue(Files.readString(jobs.resolve("farmer.json")).contains("teleport"), "an edited file must be kept");
        assertFalse(StarterLibrary.active().jobs().containsKey("farmer"), "an invalid file is skipped");
        assertTrue(StarterLibrary.active().jobs().containsKey("mine"));
        assertTrue(StarterLibrary.active().jobs().containsKey("woodcutter"), "missing shipped files are copied");
        assertTrue(Files.exists(config.resolve("library/buildings/small_house.json")));
    }
}
