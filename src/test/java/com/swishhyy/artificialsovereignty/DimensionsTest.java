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
        memory.traversed(OVERWORLD, 1, 70, 0, NETHER, 0, 40, 0, 3);
        memory.traversed(OVERWORLD, 0, 70, 0, NETHER, 1, 40, 0, 4);
        assertEquals(2, memory.portals().size());
        KnownPortal entry = memory.portals().get(0);
        KnownPortal exit = memory.portals().get(1);
        assertEquals(NETHER, entry.destination);
        assertEquals(2, entry.uses);
        assertEquals(OVERWORLD, exit.destination);
        assertEquals(0, exit.uses);
        assertTrue(memory.render(4).contains("overworld 0,70,0 -> the_nether, used 2x, seen 0d ago"));
        assertThrows(IllegalArgumentException.class, () -> memory.traversed(NETHER, 0, 0, 0, NETHER, 5, 5, 5, 4));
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
            memory.traversed(OVERWORLD, i * 1000, 64, -i * 1000, NETHER, i * 125, 64, -i * 125, 10);
        assertEquals(PortalMemory.MAX_PORTALS, memory.portals().size());
        assertFalse(memory.render(10).isBlank());
        assertEquals("", new PortalMemory().render(0));
    }

    @Test void primitivesAreCatalogued() {
        assertTrue(PrimitiveCatalog.contains("light_portal"));
        assertTrue(PrimitiveCatalog.contains("use_portal"));
    }

    @Test void portalMemorySurvivesSaveAndOldSavesLoadEmpty(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("state.json");
        var kingdom = new KingdomState();
        kingdom.portals().traversed(OVERWORLD, 1, 70, 2, NETHER, 0, 40, 0, 3);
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
