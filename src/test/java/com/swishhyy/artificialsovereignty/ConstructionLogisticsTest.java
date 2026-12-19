package com.swishhyy.artificialsovereignty;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.construction.BlockReservations;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.construction.Orientation;
import com.swishhyy.artificialsovereignty.construction.ProjectsField;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.logistics.ItemReservations;
import com.swishhyy.artificialsovereignty.logistics.StorageField;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ConstructionLogisticsTest {
    private static final Map<String, int[]> UNIT = Map.of("north", new int[] {0, -1}, "south", new int[] {0, 1},
        "east", new int[] {1, 0}, "west", new int[] {-1, 0});

    private static Blueprint hut() {
        return new Blueprint("hut", List.of(new Blueprint.Placement(0, 0, 0, "oak_planks"),
            new Blueprint.Placement(1, 0, 0, "minecraft:oak_planks"), new Blueprint.Placement(0, 1, 2, "oak_stairs", "south")));
    }

    @Test void rotationIsClockwiseAndMirrorFlipsTheNamedAxis() {
        assertArrayEquals(new int[] {1, 2}, Orientation.NONE.offset(1, 2));
        assertArrayEquals(new int[] {-2, 1}, new Orientation(90, "none").offset(1, 2));
        assertArrayEquals(new int[] {-1, -2}, new Orientation(180, "none").offset(1, 2));
        assertArrayEquals(new int[] {2, -1}, new Orientation(270, "none").offset(1, 2));
        assertArrayEquals(new int[] {-1, 2}, new Orientation(0, "x").offset(1, 2));
        assertArrayEquals(new int[] {1, -2}, new Orientation(0, "z").offset(1, 2));
        assertArrayEquals(new int[] {-2, -1}, new Orientation(90, "x").offset(1, 2), "mirror first, then rotate");
        assertEquals("east", new Orientation(90, "none").facing("north"));
        assertEquals("west", new Orientation(0, "x").facing("east"));
        assertEquals("north", new Orientation(0, "x").facing("north"));
    }

    @Test void facingsTurnExactlyLikePositions() {
        for (int rotation : Orientation.ROTATIONS)
            for (String mirror : Orientation.MIRRORS) {
                Orientation orientation = new Orientation(rotation, mirror);
                UNIT.forEach((facing, vector) -> assertArrayEquals(UNIT.get(orientation.facing(facing)),
                    orientation.offset(vector[0], vector[1]), orientation + " " + facing));
            }
    }

    @Test void orientationRejectsUnsupportedValues() {
        assertThrows(IllegalArgumentException.class, () -> Orientation.parse("45", null));
        assertThrows(IllegalArgumentException.class, () -> Orientation.parse("ninety", null));
        assertThrows(IllegalArgumentException.class, () -> Orientation.parse(null, "y"));
        assertEquals(Orientation.NONE, Orientation.parse(null, null));
    }

    @Test void blueprintFacingIsOptionalAndValidated() {
        var loaded = new Gson().fromJson("{\"id\":\"w\",\"blocks\":[{\"x\":0,\"y\":0,\"z\":0,\"item\":\"stone\"}]}", Blueprint.class);
        assertNull(loaded.blocks().getFirst().facing());
        assertDoesNotThrow(() -> Blueprint.validate(hut()));
        assertThrows(IllegalArgumentException.class, () -> Blueprint.validate(
            new Blueprint("bad", List.of(new Blueprint.Placement(0, 0, 0, "oak_stairs", "up")))));
    }

    @Test void materialEstimateCountsOneItemPerPlacementIgnoringDefaultNamespace() {
        assertEquals(Map.of("oak_planks", 2, "oak_stairs", 1), Materials.of(hut().blocks()));
        assertEquals("hut: {oak_planks=2, oak_stairs=1}", Materials.summary(Map.of("hut", hut())));
    }

    @Test void projectTargetsApplyOrientationAroundTheAnchor() {
        var project = new ConstructionProject("p", hut(), 100, 64, 200, "minecraft:overworld", new Orientation(90, "none"), null, 3);
        var targets = project.targets();
        assertEquals(new ConstructionProject.Target(1, 100, 64, 201, "minecraft:oak_planks", "east"), targets.get(1));
        assertEquals(new ConstructionProject.Target(2, 98, 65, 200, "oak_stairs", "west"), targets.get(2));
        assertEquals(Map.of("oak_planks", 2, "oak_stairs", 1), project.missing, "needs everything before any survey");
    }

    @Test void surveyBookkeepingTracksPlacedMissingObstructedAndCompletion() {
        var project = new ConstructionProject("p", hut(), 0, 64, 0, "minecraft:overworld", Orientation.NONE, null, 1);
        project.recordSurvey(target -> target.index() == 0, target -> target.index() == 2, 4);
        assertEquals(1, project.placed);
        assertEquals(1, project.obstructed);
        assertEquals(Map.of("oak_planks", 1, "oak_stairs", 1), project.missing);
        assertFalse(project.complete);
        assertTrue(project.summary().contains("1/3 placed"), project.summary());
        project.recordSurvey(target -> true, target -> false, 5);
        assertTrue(project.complete);
        assertTrue(project.missing.isEmpty());
        project.recordSurvey(target -> target.index() != 1, target -> false, 6);
        assertTrue(project.complete, "completion is kept; later damage is a repair");
        assertTrue(project.summary().contains("complete, 1 blocks need repair"), project.summary());
    }

    @Test void blockReservationsNeverHandTheSamePositionToTwoBuilders() {
        var leases = new BlockReservations();
        assertEquals(0, leases.reserve("a", List.of(0, 1, 2), 0));
        assertEquals(1, leases.reserve("b", List.of(0, 1, 2), 0));
        assertEquals(0, leases.reserve("a", List.of(0, 1, 2), 10), "a builder keeps its own position");
        assertEquals(2, leases.reserve("c", List.of(0, 1, 2), 10));
        assertEquals(-1, leases.reserve("d", List.of(0, 1, 2), 10));
        leases.release("b");
        assertEquals(1, leases.reserve("d", List.of(0, 1, 2), 10));
        assertEquals(0, leases.reserve("e", List.of(0), 10 + BlockReservations.LEASE_TICKS), "expired leases free their position");
    }

    @Test void itemReservationsStopTwoHaulersClaimingTheSameItems() {
        var holds = new ItemReservations();
        assertTrue(holds.reserve("granary", "bread", "a", 6, 10, 0));
        assertFalse(holds.reserve("granary", "bread", "b", 5, 10, 0), "only 4 are unreserved");
        assertTrue(holds.reserve("granary", "bread", "b", 4, 10, 0));
        assertEquals(6, holds.reservedByOthers("granary", "bread", "b", 0));
        assertTrue(holds.reserve("granary", "bread", "a", 6, 10, 5), "renewing one's own hold does not count against it");
        assertEquals(0, holds.reservedByOthers("granary", "wheat", "b", 5), "other items are unaffected");
        holds.release("a");
        assertTrue(holds.reserve("granary", "bread", "c", 6, 10, 5));
        assertEquals(0, holds.reservedByOthers("granary", "bread", "z", 5 + ItemReservations.LEASE_TICKS), "holds expire");
    }

    @Test void storageIndexReportsAgeStalenessAndDestruction() {
        var registry = new StorageRegistry();
        registry.register("granary", 1, 64, 2, "minecraft:overworld", "food");
        registry.register("shed", 5, 64, 5, "minecraft:overworld", null);
        registry.register("depot", 9, 64, 9, "minecraft:overworld", null);
        registry.record("granary", Map.of("minecraft:bread", 12), 10);
        registry.record("shed", Map.of("bread", 3, "oak_planks", 20), 5);
        registry.markDestroyed("depot", 9);
        String summary = registry.summary(10);
        assertTrue(summary.startsWith("indexed totals {bread=15, oak_planks=20}"), summary);
        assertTrue(summary.contains("granary (food) 1,64,2: {bread=12} counted today"), summary);
        assertTrue(summary.contains("counted 5d ago STALE"), summary);
        assertTrue(summary.contains("depot 9,64,9: DESTROYED"), summary);
        assertEquals(12, registry.sites.get("granary").indexed("minecraft:bread"));
        registry.register("granary", 1, 64, 2, "minecraft:overworld", "grain");
        assertEquals(12, registry.sites.get("granary").indexed("bread"), "same position keeps its index");
        registry.register("depot", 9, 64, 9, "minecraft:overworld", null);
        assertFalse(registry.sites.get("depot").destroyed, "registering again where a container stands clears the flag");
        registry.register("granary", 2, 64, 2, "minecraft:overworld", "grain");
        assertEquals(-1, registry.sites.get("granary").observedDay, "a moved storage must be counted again");
    }

    @Test void decisionFieldsValidateStrictlyAndParse() {
        var orders = ProjectsField.parse(JsonParser.parseString(
            "{\"create\":[{\"id\":\"hall\",\"blueprint\":\"hut\",\"x\":1,\"y\":64,\"z\":-3,\"rotation\":180,\"mirror\":\"z\",\"storage\":\"site\"}],"
                + "\"cancel\":[\"old\"]}"));
        assertEquals(new Orientation(180, "z"), orders.create().getFirst().orientation());
        assertEquals(List.of("old"), orders.cancel());
        for (String bad : List.of("{\"create\":[{\"id\":\"a\",\"blueprint\":\"hut\",\"x\":1,\"y\":2,\"z\":3,\"rotation\":45}]}",
            "{\"create\":[{\"id\":\"a\",\"blueprint\":\"hut\",\"x\":1,\"y\":2}]}",
            "{\"create\":[{\"id\":\"a\",\"blueprint\":\"hut\",\"x\":1.5,\"y\":2,\"z\":3}]}",
            "{\"create\":[{\"id\":\"a\",\"blueprint\":\"hut\",\"x\":1,\"y\":2,\"z\":3,\"colour\":\"x\"}]}",
            "{\"build\":[]}", "[]"))
            assertThrows(IllegalArgumentException.class, () -> ProjectsField.parse(JsonParser.parseString(bad)), bad);
        var storage = StorageField.parse(JsonParser.parseString("{\"granary\":{\"x\":1,\"y\":64,\"z\":2,\"category\":\"food\"},\"old\":\"\"}"));
        assertEquals(new StorageField.Site(1, 64, 2, "food"), storage.get("granary"));
        assertTrue(storage.containsKey("old") && storage.get("old") == null);
        for (String bad : List.of("{\"Bad Name\":{\"x\":1,\"y\":2,\"z\":3}}", "{\"a\":{\"x\":1,\"y\":2}}", "{\"a\":\"chest\"}"))
            assertThrows(IllegalArgumentException.class, () -> StorageField.parse(JsonParser.parseString(bad)), bad);
        assertDoesNotThrow(() -> KingDecision.parse("{\"projects\":{\"cancel\":[\"a\"]},\"storage\":{\"a\":\"\"}}"));
        assertTrue(PrimitiveCatalog.names().containsAll(List.of("build_project", "repair_project", "haul", "inventory_storage")));
    }

    @Test void constructionRecordsPersistAndOldSavesLoadWithoutThem(@TempDir Path directory) throws Exception {
        var kingdom = new KingdomState();
        kingdom.construction().projects.put("p", new ConstructionProject("p", hut(), 0, 64, 0, "minecraft:overworld",
            new Orientation(270, "x"), "site", 2));
        kingdom.construction().projects.get("p").reservations().reserve("a", List.of(0), 0);
        kingdom.construction().storage().register("site", 1, 64, 1, "minecraft:overworld", null);
        Path file = directory.resolve("artificial-sovereignty.json");
        WorldStateStore.save(file, Map.of("king_1", kingdom), 1_000);
        var loaded = WorldStateStore.load(file, 2_000).kingdoms().get("king_1").construction();
        var project = loaded.projects.get("p");
        assertEquals(new Orientation(270, "x"), project.orientation());
        assertEquals("south", project.blueprint.blocks().get(2).facing());
        assertEquals(-1, project.reservations().reserve("b", List.of(0), 0), "leases are saved (in game time) across a reload");
        assertTrue(loaded.storage().sites.containsKey("site"));
        Files.writeString(file, "{\"formatVersion\":2,\"kingdoms\":{\"king_1\":{\"objective\":\"old\"}}}");
        var old = WorldStateStore.load(file, 3_000).kingdoms().get("king_1");
        assertNull(old.construction);
        assertTrue(old.construction().projects.isEmpty());
    }

    @Test void storageUsedByAProjectCannotBeForgottenUnlessTheProjectIsCancelled() {
        var config = com.swishhyy.artificialsovereignty.config.ModConfiguration.defaults();
        var kingdom = new KingdomState();
        kingdom.construction().storage().register("site", 0, 64, 0, "minecraft:overworld", null);
        kingdom.construction().projects.put("hall", new ConstructionProject("hall", new Blueprint("b", List.of(new Blueprint.Placement(0, 0, 0, "stone"))),
            0, 64, 0, "minecraft:overworld", com.swishhyy.artificialsovereignty.construction.Orientation.NONE, "site", 0));
        var handler = new com.swishhyy.artificialsovereignty.world.logistics.StorageHandler();
        var forget = JsonParser.parseString("{\"site\":\"\"}");
        var alone = JsonParser.parseString("{\"storage\":{\"site\":\"\"}}").getAsJsonObject();
        var error = assertThrows(IllegalArgumentException.class, () -> handler.prepare(context(config, kingdom, alone), forget));
        assertTrue(error.getMessage().contains("project hall uses it"), error.getMessage());
        var withCancel = JsonParser.parseString("{\"storage\":{\"site\":\"\"},\"projects\":{\"cancel\":[\"hall\"]}}").getAsJsonObject();
        assertNotNull(handler.prepare(context(config, kingdom, withCancel), forget));
        assertEquals(java.util.Set.of("site"), StorageField.forgotten(forget));
    }

    private static com.swishhyy.artificialsovereignty.world.decision.DecisionContext context(
            com.swishhyy.artificialsovereignty.config.ModConfiguration config, KingdomState kingdom, com.google.gson.JsonObject decision) {
        return new com.swishhyy.artificialsovereignty.world.decision.DecisionContext(null, config, config.kings().getFirst(), kingdom,
            Map.of(), (id, category, summary) -> {}, decision);
    }
}
