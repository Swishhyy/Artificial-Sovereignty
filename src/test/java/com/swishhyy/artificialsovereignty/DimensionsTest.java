package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import com.swishhyy.artificialsovereignty.world.dimensions.KnownPortal;
import com.swishhyy.artificialsovereignty.world.dimensions.PortalMemory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class DimensionsTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";

    @Test void sightingsOfOneFrameMergeAndDestinationStaysUnknown() {
        var memory = new PortalMemory();
        memory.sighted(OVERWORLD, 10, 64, 10, 1);
        memory.sighted(OVERWORLD, 11, 66, 10, 2);
        memory.sighted(NETHER, 10, 64, 10, 2);
        memory.sighted(OVERWORLD, 11 + PortalMemory.SAME_PORTAL_DISTANCE + 1, 64, 10, 2);
        assertEquals(3, memory.portals().size());
        KnownPortal merged = memory.portals().get(0);
        assertEquals(1, merged.firstSeenDay);
        assertEquals(2, merged.lastSeenDay);
        assertNull(merged.destination, "seeing a portal never reveals where it leads");
        assertTrue(memory.render(2).contains("overworld 11,66,10 -> untraversed"));
    }

    @Test void traversalLinksBothSidesAndCountsUses() {
        var memory = new PortalMemory();
        memory.sighted(OVERWORLD, 0, 70, 0, 1);
        trip(memory, 1, 70, 0, 0, 40, 0, 3);
        trip(memory, 0, 70, 0, 1, 40, 0, 4);
        assertEquals(2, memory.portals().size());
        KnownPortal entry = memory.portals().get(0);
        KnownPortal exit = memory.portals().get(1);
        assertEquals(NETHER, entry.destination);
        assertEquals(2, entry.uses);
        assertEquals(OVERWORLD, exit.destination);
        assertEquals(0, exit.uses);
        assertTrue(memory.render(4).contains("overworld 0,70,0 -> the_nether, used 2x, seen 0d ago"));
        assertThrows(IllegalArgumentException.class, () -> memory.entered(NETHER, 0, 0, 0, NETHER, 4));
        assertThrows(IllegalArgumentException.class, () -> memory.exited(NETHER, 0, 0, 0, "bad id", 4));
    }

    @Test void aTripWithoutAFoundExitRecordsOnlyTheEntry() {
        var memory = new PortalMemory();
        memory.entered(OVERWORLD, 5, 64, 5, NETHER, 1);
        assertEquals(1, memory.portals().size());
        assertEquals(NETHER, memory.portals().getFirst().destination);
    }

    private static void trip(PortalMemory memory, int x, int y, int z, int exitX, int exitY, int exitZ, long day) {
        memory.entered(OVERWORLD, x, y, z, NETHER, day);
        memory.exited(NETHER, exitX, exitY, exitZ, OVERWORLD, day);
    }

    @Test void fullMemoryEvictsTheOldestLeastUsedPortal() {
        var memory = new PortalMemory();
        for (int i = 0; i < PortalMemory.MAX_PORTALS; i++) memory.sighted(OVERWORLD, i * 100, 64, 0, i);
        memory.sighted(OVERWORLD, 0, 64, 0, 50);
        memory.sighted(OVERWORLD, 9999, 64, 0, 50);
        assertEquals(PortalMemory.MAX_PORTALS, memory.portals().size());
        assertTrue(memory.portals().stream().anyMatch(p -> p.x == 0), "refreshed portal kept");
        assertTrue(memory.portals().stream().noneMatch(p -> p.x == 100), "oldest unrefreshed portal evicted");
    }

    @Test void forgetRemovesOnlyThatDimensionsPortal() {
        var memory = new PortalMemory();
        memory.sighted(OVERWORLD, 0, 64, 0, 1);
        memory.sighted(NETHER, 0, 64, 0, 1);
        assertEquals(1, memory.forget(OVERWORLD, 2, 65, 1));
        assertEquals(0, memory.forget(OVERWORLD, 2, 65, 1));
        assertEquals(NETHER, memory.portals().getFirst().dimension);
    }

    @Test void invalidDimensionsAndPositionsAreRejected() {
        var memory = new PortalMemory();
        assertThrows(IllegalArgumentException.class, () -> memory.sighted("Nether", 0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> memory.sighted(null, 0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> memory.sighted("minecraft:" + "a".repeat(64), 0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> memory.sighted(OVERWORLD, 30_000_001, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> memory.sighted(OVERWORLD, 0, 5000, 0, 1));
        assertDoesNotThrow(() -> memory.sighted("mymod:deep/caves", -30_000_000, -64, 0, 1));
        assertEquals(1, memory.portals().size());
    }

    @Test void renderStaysWithinTheObservationBudgetWhenFull() {
        var memory = new PortalMemory();
        for (int i = 0; i < PortalMemory.MAX_PORTALS; i++)
            trip(memory, -29_999_000 + i * 1000, -64, -29_999_000 + i * 1000, -3_749_000 + i * 125, 64, i * 125, 1_000_000);
        assertEquals(PortalMemory.MAX_PORTALS, memory.portals().size());
        String rendered = memory.render(1_000_000);
        assertTrue(rendered.length() <= 800, rendered.length() + " characters");
        assertEquals(PortalMemory.RENDERED_PORTALS, rendered.split("; ").length);
        assertEquals("", new PortalMemory().render(0));
    }

    @Test void primitivesAreCatalogued() {
        assertTrue(PrimitiveCatalog.contains("light_portal"));
        assertTrue(PrimitiveCatalog.contains("use_portal"));
    }

    @Test void portalMemorySurvivesSaveAndOldSavesLoadEmpty(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("state.json");
        var kingdom = new KingdomState();
        trip(kingdom.portals(), 1, 70, 2, 0, 40, 0, 3);
        WorldStateStore.save(file, Map.of("k", kingdom), 1_000);
        var loaded = WorldStateStore.load(file, 2_000).kingdoms().get("k").portals().portals();
        assertEquals(2, loaded.size());
        assertEquals(NETHER, loaded.getFirst().destination);
        assertEquals(1, loaded.getFirst().uses);

        Files.writeString(file, "{\"formatVersion\":2,\"kingdoms\":{\"old\":{\"kingUuid\":null}}}");
        var old = WorldStateStore.load(file, 3_000).kingdoms().get("old");
        assertNull(old.portals);
        assertTrue(old.portals().portals().isEmpty());
    }
}
