package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import com.swishhyy.artificialsovereignty.world.dimensions.DimensionSettings;
import com.swishhyy.artificialsovereignty.world.dimensions.EyeBearings;
import com.swishhyy.artificialsovereignty.world.dimensions.PortalMemory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class DimensionsWave3Test {
    private static final String NETHER = "minecraft:the_nether";

    @Test void compassBearingsAreClockwiseFromNorthAndRounded() {
        assertEquals(0, EyeBearings.compass(0, -100));
        assertEquals(90, EyeBearings.compass(100, 0));
        assertEquals(180, EyeBearings.compass(0, 100));
        assertEquals(270, EyeBearings.compass(-100, 0));
        assertEquals(45, EyeBearings.compass(100, -98));
        assertEquals(0, EyeBearings.compass(-1, -1000), "359.9 rounds back to north");
    }

    @Test void eyesThatSinkRevealNoDirectionAndThrowsCoolDown() {
        var bearings = new EyeBearings();
        assertFalse(bearings.coolingDown(0));
        var near = bearings.record("minecraft:overworld", 10, 20, 5, 5, 3, 1_000);
        assertEquals(-1, near.degrees);
        assertTrue(bearings.coolingDown(1_000 + EyeBearings.THROW_COOLDOWN_TICKS - 1));
        assertFalse(bearings.coolingDown(1_000 + EyeBearings.THROW_COOLDOWN_TICKS));
        bearings.record("minecraft:overworld", 0, 0, 500, 0, 4, 2_000);
        String text = bearings.render(4);
        assertTrue(text.startsWith("from 0,0 flew 90deg (0d ago)"), text);
        assertTrue(text.contains("from 10,20 sank here (1d ago)"), text);
        assertFalse(text.contains("500"), "a bearing never leaks the distance");
    }

    @Test void bearingsAreBoundedAndValidated() {
        var bearings = new EyeBearings();
        for (int i = 0; i < EyeBearings.MAX_BEARINGS + 5; i++) bearings.record("minecraft:overworld", i, 0, 0, -100, i, i * 200L);
        assertEquals(EyeBearings.MAX_BEARINGS, bearings.bearings().size());
        assertEquals(5, bearings.bearings().getFirst().x, "oldest throws are dropped first");
        assertThrows(IllegalArgumentException.class, () -> bearings.record("Bad Dimension", 0, 0, 1, 1, 0, 0));
    }

    @Test void dimensionSettingsDefaultAndValidate() {
        var defaults = DimensionSettings.defaults();
        assertEquals(DimensionSettings.NEAR_PORTALS, defaults.foreignEdits());
        assertEquals(List.of("minecraft:overworld", "minecraft:the_nether"), defaults.netherPortalDimensions());
        assertDoesNotThrow(defaults::validate);
        assertThrows(IllegalArgumentException.class,
            () -> new DimensionSettings("everywhere", null, null, null, null).validate());
        assertThrows(IllegalArgumentException.class,
            () -> new DimensionSettings(null, 0, null, null, null).validate());
        assertThrows(IllegalArgumentException.class,
            () -> new DimensionSettings(null, null, null, List.of("not an id"), null).validate());
    }

    @Test void dimensionSettingsLoadFromJsonKeepingDefaultsForMissingKeys(@TempDir Path directory) throws Exception {
        Files.createDirectories(directory.resolve(DimensionSettings.FILE_NAME).getParent());
        Files.writeString(directory.resolve(DimensionSettings.FILE_NAME),
            "{\"foreignEdits\":\"anywhere\",\"portalBlocks\":[\"examplemod:aether_portal\"]}");
        var loaded = DimensionSettings.load(directory);
        assertEquals(DimensionSettings.ANYWHERE, loaded.foreignEdits());
        assertEquals(DimensionSettings.DEFAULT_OUTPOST_RADIUS, loaded.outpostRadius());
        assertEquals(List.of("examplemod:aether_portal"), loaded.portalBlocks());
        assertTrue(loaded.endPortalFrames());
    }

    @Test void foreignEditsNeedATraversedPortalNearbyUnderTheOutpostRule() {
        var portals = new PortalMemory();
        var rule = new DimensionSettings(DimensionSettings.NEAR_PORTALS, 50, null, null, null);
        portals.sighted(NETHER, 100, 64, 100, 1);
        assertFalse(rule.allowsForeignEdit(portals, NETHER, 110, 110), "a portal only seen, never used, is no outpost");
        portals.exited(NETHER, 100, 64, 100, "minecraft:overworld", 2);
        assertTrue(rule.allowsForeignEdit(portals, NETHER, 150, 50));
        assertFalse(rule.allowsForeignEdit(portals, NETHER, 151, 100));
        assertFalse(rule.allowsForeignEdit(portals, "minecraft:the_end", 100, 100));
        assertTrue(new DimensionSettings(DimensionSettings.ANYWHERE, null, null, null, null)
            .allowsForeignEdit(portals, "minecraft:the_end", 9_000, 9_000));
        assertFalse(new DimensionSettings(DimensionSettings.NONE, null, null, null, null)
            .allowsForeignEdit(portals, NETHER, 100, 100));
    }

    @Test void structureBlocksAreRecognisedByWhatAPlayerWouldCallThem() {
        assertEquals(FeatureKind.STRUCTURE, FeatureKind.classify("minecraft:nether_bricks"));
        assertEquals("fortress", FeatureKind.detail(FeatureKind.STRUCTURE, "minecraft:nether_brick_fence"));
        assertEquals("bastion", FeatureKind.detail(FeatureKind.STRUCTURE, "minecraft:gilded_blackstone"));
        assertEquals("end_portal_frame", FeatureKind.detail(FeatureKind.STRUCTURE, "minecraft:end_portal_frame"));
        assertNotEquals(FeatureKind.STRUCTURE, FeatureKind.classify("othermod:nether_bricks"));
        assertEquals(FeatureKind.DANGER, FeatureKind.classify("minecraft:lava"));
    }

    @Test void newPrimitivesAreCatalogued() {
        for (String name : List.of("throw_eye", "fill_end_portal", "use_bucket", "barter_piglin"))
            assertTrue(PrimitiveCatalog.contains(name), name);
    }

    @Test void portalKindAndEyeBearingsSurviveSaveAndOldSavesLoadNull(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("state.json");
        var kingdom = new KingdomState();
        kingdom.portals().sighted("minecraft:overworld", 5, 30, 5, 1).kind = "minecraft:end_portal";
        kingdom.eyeBearings().record("minecraft:overworld", 1, 2, 0, -300, 1, 10);
        WorldStateStore.save(file, Map.of("k", kingdom), 1_000);
        var loaded = WorldStateStore.load(file, 2_000).kingdoms().get("k");
        assertEquals("minecraft:end_portal", loaded.portals().portals().getFirst().kind);
        assertTrue(loaded.portals().render(1).startsWith("end_portal overworld 5,30,5"), loaded.portals().render(1));
        assertEquals(0, loaded.eyeBearings().bearings().getFirst().degrees);
        WorldStateStore.save(file, Map.of("old", new KingdomState()), 3_000);
        assertNull(WorldStateStore.load(file, 4_000).kingdoms().get("old").eyeBearings);
    }
}
