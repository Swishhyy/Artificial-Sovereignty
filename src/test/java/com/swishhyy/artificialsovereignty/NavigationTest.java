package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.Journey;
import com.swishhyy.artificialsovereignty.navigation.Place;
import com.swishhyy.artificialsovereignty.navigation.PlacesField;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.navigation.WaypointPlanner;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class NavigationTest {
    private static final String OVERWORLD = "minecraft:overworld";

    @Test void nearbySightingsMergeAndDistantOnesDoNot() {
        var memory = new GeographyMemory();
        assertTrue(memory.observe(FeatureKind.FOREST, "oak_log", 0, 64, 0, OVERWORLD, 1));
        assertFalse(memory.observe(FeatureKind.FOREST, "oak_log", 10, 65, 5, OVERWORLD, 2), "merged, not new");
        memory.observe(FeatureKind.FOREST, "birch_log", 10, 65, 5, OVERWORLD, 2);
        memory.observe(FeatureKind.FOREST, "oak_log", 200, 64, 0, OVERWORLD, 2);
        memory.observe(FeatureKind.FOREST, "oak_log", 0, 64, 0, "minecraft:the_nether", 2);
        assertEquals(4, memory.features().size());
        var merged = memory.features().get(0);
        assertEquals(2, merged.sightings);
        assertEquals(1, merged.firstSeenDay);
        assertEquals(2, merged.lastSeenDay);
        assertEquals(10, merged.x);
    }

    @Test void oldFeaturesAreFlaggedStale() {
        var memory = new GeographyMemory();
        memory.observe(FeatureKind.ORE, "iron_ore", 5, 40, 5, OVERWORLD, 1);
        memory.observe(FeatureKind.WATER, "water", 50, 62, 5, OVERWORLD, 9);
        assertFalse(GeographyMemory.isStale(3, 3 + GeographyMemory.STALE_AFTER_DAYS));
        assertTrue(GeographyMemory.isStale(3, 4 + GeographyMemory.STALE_AFTER_DAYS));
        String text = memory.render(10);
        assertTrue(text.contains("ore iron_ore 5,40,5 seen 9d ago (stale)"), text);
        assertTrue(text.contains("water 50,62,5 seen 1d ago;"), text);
        assertTrue(text.indexOf("water") < text.indexOf("iron_ore"), "freshest first");
        memory.name("hall", new Place(0, 64, 0, OVERWORLD, "n".repeat(PlacesField.MAX_NOTE), 10));
        assertFalse(memory.render(10).contains("n".repeat(25)), "long notes are shortened");
    }

    @Test void fullMemoryEvictsTheOldestFeatureButKeepsNamedPlaces() {
        var memory = new GeographyMemory();
        memory.name("home", new Place(0, 64, 0, OVERWORLD, "", 0));
        for (int i = 0; i < GeographyMemory.MAX_FEATURES; i++)
            memory.observe(FeatureKind.ORE, "coal_ore", i * 100, 50, 0, OVERWORLD, i == 7 ? 0 : 5);
        memory.observe(FeatureKind.ORE, "gold_ore", -500, 20, 0, OVERWORLD, 6);
        assertEquals(GeographyMemory.MAX_FEATURES, memory.features().size());
        assertTrue(memory.features().stream().noneMatch(f -> f.x == 700), "oldest evicted");
        assertTrue(memory.features().stream().anyMatch(f -> f.detail.equals("gold_ore")));
        assertTrue(memory.places().containsKey("home"));
    }

    @Test void placeCapIsSeparate() {
        var memory = new GeographyMemory();
        for (int i = 0; i < GeographyMemory.MAX_PLACES; i++) memory.name("p" + i, new Place(i, 64, 0, OVERWORLD, "", 0));
        memory.name("p0", new Place(9, 64, 9, OVERWORLD, "moved", 1));
        assertThrows(IllegalArgumentException.class, () -> memory.name("extra", new Place(0, 0, 0, OVERWORLD, "", 0)));
        assertTrue(memory.forget("p1"));
        assertFalse(memory.forget("p1"));
        assertDoesNotThrow(() -> memory.name("extra", new Place(0, 0, 0, OVERWORLD, "", 0)));
    }

    @Test void revisitingForgetsOnlyMissingFeaturesInsideTheRegion() {
        var memory = new GeographyMemory();
        memory.observe(FeatureKind.ORE, "iron_ore", 2, 40, 2, OVERWORLD, 1);
        memory.observe(FeatureKind.ORE, "gold_ore", 3, 41, 3, OVERWORLD, 1);
        memory.observe(FeatureKind.ORE, "coal_ore", 100, 40, 2, OVERWORLD, 1);
        memory.observe(FeatureKind.ORE, "copper_ore", 2, 40, 2, "minecraft:the_nether", 1);
        int forgotten = memory.forgetMissing(OVERWORLD, -6, 37, -6, 6, 44, 6, f -> !f.detail.equals("iron_ore"), 2);
        assertEquals(1, forgotten);
        assertEquals(List.of("gold_ore", "coal_ore", "copper_ore", "depleted iron_ore"), memory.features().stream().map(f -> f.detail).toList());
        assertEquals(1, memory.forgetMissing(OVERWORLD, -6, 37, -6, 6, 44, 6, f -> f.kind != FeatureKind.ORE, 3));
        assertEquals(List.of("coal_ore", "copper_ore", "depleted iron_ore", "depleted gold_ore"),
            memory.features().stream().map(f -> f.detail).toList());
    }

    @Test void blocksAreClassifiedWithoutMinecraft() {
        assertEquals(FeatureKind.FOREST, FeatureKind.classify("minecraft:oak_log"));
        assertNull(FeatureKind.classify("minecraft:stripped_oak_log"));
        assertEquals(FeatureKind.ORE, FeatureKind.classify("minecraft:deepslate_iron_ore"));
        assertEquals(FeatureKind.SETTLEMENT, FeatureKind.classify("minecraft:red_bed"));
        assertTrue(FeatureKind.isDangerous("minecraft:lava"));
        assertTrue(FeatureKind.isDangerous("minecraft:cactus"));
        assertNull(FeatureKind.classify("minecraft:stone"));
        assertEquals("iron_ore", FeatureKind.detail(FeatureKind.ORE, "minecraft:iron_ore"));
        assertEquals("create:zinc_ore", FeatureKind.detail(FeatureKind.ORE, "create:zinc_ore"));
        assertEquals("settlement", FeatureKind.detail(FeatureKind.SETTLEMENT, "minecraft:red_bed"));
    }

    @Test void memoryPersistsAndOldSavesGetAnEmptyMemory(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        var state = new KingdomState();
        GeographyMemory.of(state).name("well", new Place(1, 2, 3, OVERWORLD, "water", 4));
        GeographyMemory.of(state).observe(FeatureKind.FARMLAND, "farmland", 5, 6, 7, OVERWORLD, 8);
        WorldStateStore.save(file, Map.of("king_1", state), 1_000);
        var loaded = GeographyMemory.of(WorldStateStore.load(file, 2_000).kingdoms().get("king_1"));
        assertEquals(new Place(1, 2, 3, OVERWORLD, "water", 4), loaded.places().get("well"));
        assertEquals(FeatureKind.FARMLAND, loaded.features().get(0).kind);

        Files.writeString(file, "{\"king_1\":{\"objective\":\"legacy\"},\"king_2\":{\"geography\":null}}");
        var legacy = WorldStateStore.load(file, 3_000).kingdoms();
        assertTrue(GeographyMemory.of(legacy.get("king_1")).places().isEmpty());
        assertTrue(GeographyMemory.of(legacy.get("king_2")).features().isEmpty());
        assertEquals("", GeographyMemory.of(legacy.get("king_2")).render(0));
        assertTrue(loaded.render(6).contains("well 1,2,3 \"water\" named 2d ago"), loaded.render(6));
    }

    @Test void candidatesHeadTowardTheGoalAndIncludeItWhenClose() {
        var far = WaypointPlanner.candidates(new Point(0, 0), new Point(100, 0), 0);
        assertEquals(List.of(new Point(24, 0), new Point(16, 0), new Point(8, 0)), far);
        var near = WaypointPlanner.candidates(new Point(0, 0), new Point(10, 0), 0);
        assertEquals(new Point(10, 0), near.get(0));
        assertTrue(near.contains(new Point(8, 0)));
        var detour = WaypointPlanner.candidates(new Point(0, 0), new Point(100, 0), 1).get(0);
        assertEquals(24, detour.distanceTo(new Point(0, 0)), 1.0, "rounded to whole blocks");
        assertTrue(detour.x() > 0 && detour.z() != 0, "detour keeps heading roughly toward the goal");
        var mirrored = WaypointPlanner.candidates(new Point(0, 0), new Point(100, 0), 2).get(0);
        assertEquals(detour.x(), mirrored.x());
        assertEquals(-detour.z(), mirrored.z());
        assertEquals(List.of(new Point(5, 5)), WaypointPlanner.candidates(new Point(5, 5), new Point(5, 5), 0));
    }

    @Test void explorationRoutes() {
        assertEquals(List.of(new Point(0, -64)), WaypointPlanner.directionRoute(new Point(0, 0), "north", 64));
        assertEquals(List.of(new Point(45, 45)), WaypointPlanner.directionRoute(new Point(0, 0), "southeast", 64));
        assertThrows(IllegalArgumentException.class, () -> WaypointPlanner.directionRoute(new Point(0, 0), "up", 64));
        assertThrows(IllegalArgumentException.class, () -> WaypointPlanner.directionRoute(new Point(0, 0), "northsouth", 64));
        var spiral = WaypointPlanner.spiralRoute(new Point(0, 0), 100, 16);
        assertEquals(List.of(new Point(16, 0), new Point(16, 16), new Point(-16, 16), new Point(-16, -16), new Point(-12, -16)), spiral);
        int walked = 0;
        Point at = new Point(0, 0);
        for (Point corner : spiral) {
            walked += (int) at.distanceTo(corner);
            at = corner;
        }
        assertEquals(100, walked);
    }

    @Test void refugeMustLeadAwayFromTheThreat() {
        assertTrue(WaypointPlanner.leadsAway(new Point(0, 0), new Point(5, 0), new Point(-20, 3)));
        assertFalse(WaypointPlanner.leadsAway(new Point(0, 0), new Point(5, 0), new Point(20, 0)));
    }

    @Test void journeyTurnsWhenStalledAndGivesUpAfterEveryHeading() {
        var journey = new Journey(new Point(0, 0), List.of(new Point(100, 0)), 1_000);
        assertEquals(Journey.Progress.ADVANCED, journey.recordDistance(100));
        assertEquals(Journey.Progress.STALLED, journey.recordDistance(99.5), "less than a block is not progress");
        for (int i = 2; i < Journey.STALL_LIMIT; i++) assertEquals(Journey.Progress.STALLED, journey.recordDistance(100));
        assertEquals(Journey.Progress.TURNED, journey.recordDistance(100));
        assertEquals(1, journey.heading());
        assertEquals(Journey.Progress.ADVANCED, journey.recordDistance(90));
        assertEquals(0, journey.heading(), "progress returns to the direct heading");
        for (int i = 0; i < WaypointPlanner.headingCount(); i++) journey.turn();
        assertTrue(journey.exhausted());
    }

    @Test void journeyLegsAndTimeout() {
        var journey = new Journey(new Point(0, 0), List.of(new Point(1, 0), new Point(2, 0)), 2);
        assertFalse(journey.finishLeg());
        assertEquals(new Point(2, 0), journey.goal());
        journey.recordDistance(5);
        journey.recordDistance(4);
        assertFalse(journey.timedOut());
        journey.recordDistance(3);
        assertTrue(journey.timedOut());
        assertTrue(journey.finishLeg());
        assertThrows(IllegalArgumentException.class, () -> new Journey(new Point(0, 0), List.of(), 1));
    }

    @Test void placesFieldValidation() {
        var field = new PlacesField();
        assertDoesNotThrow(() -> field.validate(JsonParser.parseString(
            "{\"home\":{\"x\":1,\"y\":64,\"z\":-3,\"dimension\":\"minecraft:the_nether\",\"note\":\"hall\"},\"old\":\"\"}")));
        for (String bad : List.of("[]", "{\"Home\":{\"x\":1,\"y\":2,\"z\":3}}", "{\"a\":{\"x\":1,\"z\":3}}",
                "{\"a\":{\"x\":1.5,\"y\":2,\"z\":3}}", "{\"a\":{\"x\":1,\"y\":2,\"z\":3,\"cmd\":\"x\"}}",
                "{\"a\":{\"x\":40000000,\"y\":2,\"z\":3}}", "{\"a\":\"forget\"}", "{\"a\":{\"x\":1,\"y\":2,\"z\":3,\"dimension\":\"nether\"}}",
                "{\"a\":{\"x\":1,\"y\":2,\"z\":3,\"note\":\"" + "n".repeat(PlacesField.MAX_NOTE + 1) + "\"}}"))
            assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString(bad)), bad);
        assertDoesNotThrow(() -> KingDecision.parse("{\"places\":{\"mine\":{\"x\":1,\"y\":12,\"z\":3}}}"));
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"places\":{\"mine\":5}}"));
    }

    @Test
    void nearestPicksTheClosestFreshFeatureOfAKindAndDetail() {
        var memory = new GeographyMemory();
        memory.observe(com.swishhyy.artificialsovereignty.navigation.FeatureKind.FOREST, "oak", 300, 64, 0, "minecraft:overworld", 1);
        memory.observe(com.swishhyy.artificialsovereignty.navigation.FeatureKind.FOREST, "birch", 60, 64, 0, "minecraft:overworld", 1);
        memory.observe(com.swishhyy.artificialsovereignty.navigation.FeatureKind.ORE, "iron_ore", 500, 20, 0, "minecraft:overworld", 1);
        assertEquals(60, memory.nearest("forest", "minecraft:overworld", 0, 0, 2).x);
        assertEquals(300, memory.nearest("forest:oak", "minecraft:overworld", 0, 0, 2).x);
        assertEquals(500, memory.nearest("ore:iron", "minecraft:overworld", 0, 0, 2).x);
        assertNull(memory.nearest("forest", "minecraft:the_nether", 0, 0, 2));
        assertNull(memory.nearest("forest", "minecraft:overworld", 0, 0, 10_000), "stale sightings are not destinations");
        assertThrows(IllegalArgumentException.class, () -> memory.nearest("danger", "minecraft:overworld", 0, 0, 2));
    }
}
