package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.navigation.Descent;
import com.swishhyy.artificialsovereignty.navigation.Feature;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.Journey;
import com.swishhyy.artificialsovereignty.navigation.Point;
import com.swishhyy.artificialsovereignty.navigation.ShareGeographyField;
import com.swishhyy.artificialsovereignty.navigation.ThreatScore;
import com.swishhyy.artificialsovereignty.navigation.TravelRoute;
import com.swishhyy.artificialsovereignty.world.navigation.NavigationSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class NavigationWave3Test {
    private static final String OVERWORLD = "minecraft:overworld";

    @Test void travelRoutesParseAndChainLongStretchesIntoLegs() {
        assertEquals(List.of(new Point(10, -5), new Point(-3, 7)), TravelRoute.parse("10,-5; -3,7"));
        assertThrows(IllegalArgumentException.class, () -> TravelRoute.parse("1,2;3"));
        assertThrows(IllegalArgumentException.class, () -> TravelRoute.parse("a,2"));
        assertThrows(IllegalArgumentException.class, () -> TravelRoute.parse("1,1;".repeat(TravelRoute.MAX_STOPS) + "1,1"));

        List<Point> legs = TravelRoute.chain(new Point(0, 0), List.of(new Point(1200, 0), new Point(1200, 100)));
        assertEquals(List.of(new Point(400, 0), new Point(800, 0), new Point(1200, 0), new Point(1200, 100)), legs);
        Point from = new Point(0, 0);
        for (Point leg : legs) {
            assertTrue(from.distanceTo(leg) <= TravelRoute.MAX_LEG, "leg " + from + " -> " + leg);
            from = leg;
        }
        assertEquals(1300, TravelRoute.length(new Point(0, 0), legs), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> TravelRoute.chain(new Point(0, 0), List.of(new Point(TravelRoute.MAX_TOTAL + 1, 0))));
    }

    @Test void journeyKnowsOriginDestinationAndCompletion() {
        var journey = new Journey(new Point(5, 5), List.of(new Point(10, 0), new Point(20, 0)), 100);
        assertEquals(new Point(5, 5), journey.origin());
        assertEquals(new Point(20, 0), journey.destination());
        assertFalse(journey.onLastLeg());
        assertFalse(journey.finishLeg());
        assertTrue(journey.onLastLeg());
        assertFalse(journey.complete());
        assertTrue(journey.finishLeg());
        assertTrue(journey.complete());
    }

    @Test void dropsDeeperThanASafeFallAreFound() {
        assertEquals(-1, Descent.firstUnsafeStep(new int[] {70, 69, 66, 66, 70}, Descent.SAFE_DROP), "3-block drops and climbs are fine");
        assertEquals(2, Descent.firstUnsafeStep(new int[] {70, 70, 66, 60}, Descent.SAFE_DROP));
        assertEquals(0, Descent.fallDamage(3));
        assertEquals(7, Descent.fallDamage(10));
    }

    @Test void threatScoreWeighsKindArmsHealthAndDistance() {
        assertEquals(0, ThreatScore.score(List.of(), 16));
        int stray = ThreatScore.score(List.of(new ThreatScore.Threat(false, false, 20, 12)), 16);
        int armedPlayerClose = ThreatScore.score(List.of(new ThreatScore.Threat(true, true, 20, 4)), 16);
        assertEquals(3, stray, "monster 2 + full health 1");
        assertEquals(6, armedPlayerClose, "player 3 + armed + strong + close");
        assertTrue(ThreatScore.score(List.of(new ThreatScore.Threat(false, false, 4, 15), new ThreatScore.Threat(false, false, 4, 15)), 16) > 2);
    }

    @Test void shareGeographyValidatesOrders() {
        var order = ShareGeographyField.parse(JsonParser.parseString("{\"king\":\"north\",\"kinds\":[\"ore\",\"WATER\"],\"limit\":5}"));
        assertEquals("north", order.king());
        assertEquals(Set.of(FeatureKind.ORE, FeatureKind.WATER), order.kinds());
        assertEquals(5, order.limit());
        for (String bad : List.of("[]", "{\"kinds\":[\"ore\"]}", "{\"king\":\"a b\",\"kinds\":[\"ore\"]}",
            "{\"king\":\"n\",\"kinds\":[]}", "{\"king\":\"n\",\"kinds\":[\"gold\"]}", "{\"king\":\"n\",\"kinds\":[\"ore\"],\"limit\":99}",
            "{\"king\":\"n\",\"kinds\":[\"ore\"],\"limit\":1.5}", "{\"king\":\"n\",\"kinds\":[\"ore\"],\"extra\":1}"))
            assertThrows(IllegalArgumentException.class, () -> ShareGeographyField.parse(JsonParser.parseString(bad)), bad);
        assertNotNull(DecisionFields.get(ShareGeographyField.NAME));
    }

    @Test void sharedFeaturesArriveAsReportsWithoutOverridingFresherSightings() {
        var giver = new GeographyMemory();
        giver.observe(FeatureKind.ORE, "iron_ore", 0, 40, 0, OVERWORLD, 5);
        giver.observe(FeatureKind.WATER, "water", 100, 62, 0, OVERWORLD, 6);
        giver.observe(FeatureKind.ORE, "coal_ore", 300, 50, 0, OVERWORLD, 2);
        var receiver = new GeographyMemory();
        receiver.observe(FeatureKind.ORE, "iron_ore", 1, 41, 1, OVERWORLD, 9);
        List<Feature> shared = giver.ownSightings(Set.of(FeatureKind.ORE), 10);
        assertEquals(List.of("iron_ore", "coal_ore"), shared.stream().map(f -> f.detail).toList(), "freshest first, kinds filtered");

        assertEquals(1, receiver.receive(shared, "west"));
        Feature known = receiver.features().stream().filter(f -> f.detail.equals("iron_ore")).findFirst().orElseThrow();
        assertNull(known.source, "own fresher sighting is kept");
        assertEquals(9, known.lastSeenDay);
        Feature reported = receiver.features().stream().filter(f -> f.detail.equals("coal_ore")).findFirst().orElseThrow();
        assertEquals("west", reported.source);
        assertEquals(2, reported.lastSeenDay, "the reporter's age is kept");
        assertTrue(receiver.render(10).contains("(reported by west)"));
        assertTrue(receiver.ownSightings(Set.of(FeatureKind.ORE), 10).stream().allMatch(f -> f.source == null), "reports are never passed on");
    }

    @Test void routesAndDepletedSitesAreRemembered() {
        var memory = new GeographyMemory();
        memory.recordRoute(new Point(0, 0), 400, 70, 10, OVERWORLD, 3);
        memory.recordRoute(new Point(1, 1), 402, 70, 12, OVERWORLD, 4);
        assertEquals(1, memory.features().size(), "same route endpoints merge");
        assertEquals(FeatureKind.ROUTE, memory.features().get(0).kind);
        memory.observe(FeatureKind.FOREST, "oak_log", 50, 64, 50, OVERWORLD, 3);
        memory.forgetMissing(OVERWORLD, 40, 60, 40, 60, 70, 60, f -> f.kind != FeatureKind.FOREST, 5);
        assertTrue(memory.features().stream().anyMatch(f -> f.kind == FeatureKind.EXTRACTION && f.detail.equals("depleted oak_log")));
    }

    @Test void onlyBlockFeaturesAreRecheckedByLooking() {
        assertEquals(FeatureKind.STRUCTURE, FeatureKind.classify("minecraft:spawner"));
        assertTrue(FeatureKind.isBlockFeature(FeatureKind.STRUCTURE, "spawner"));
        assertTrue(FeatureKind.isBlockFeature(FeatureKind.DANGER, "lava"));
        assertFalse(FeatureKind.isBlockFeature(FeatureKind.DANGER, FeatureKind.CLIFF));
        for (FeatureKind kind : List.of(FeatureKind.CAVE, FeatureKind.ROUTE, FeatureKind.EXTRACTION, FeatureKind.CIVILIZATION, FeatureKind.CLAIM))
            assertFalse(FeatureKind.isBlockFeature(kind, kind.label()), kind.label());
    }

    @Test void navigationPrimitivesAreCatalogued() {
        assertTrue(PrimitiveCatalog.names().containsAll(List.of("follow", "escort", "pursue", "assess_threat", "climb",
            "bridge", "scaffold", "dismantle", "mount", "dismount", "ride")));
    }

    @Test void navigationSettingsDefaultAndValidate(@TempDir Path directory) throws Exception {
        Files.createDirectories(directory.resolve(NavigationSettings.FILE_NAME).getParent());
        Files.writeString(directory.resolve(NavigationSettings.FILE_NAME), "{\"allowBuilding\":false}");
        var settings = NavigationSettings.load(directory);
        assertFalse(settings.allowBuilding());
        assertTrue(settings.allowVehicles());
        assertEquals(16, settings.maxBridgeLength());
        assertThrows(IllegalArgumentException.class, () -> new NavigationSettings(true, 0, 12, true).validate());
        assertThrows(IllegalArgumentException.class, () -> new NavigationSettings(true, 16, 99, true).validate());
    }
}
