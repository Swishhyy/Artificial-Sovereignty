package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.world.farming.FoodRunway;
import com.swishhyy.artificialsovereignty.world.gathering.BreakTiming;
import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import com.swishhyy.artificialsovereignty.world.gathering.SaplingNames;
import com.swishhyy.artificialsovereignty.world.gathering.TreeScan;
import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import static org.junit.jupiter.api.Assertions.*;

class GatheringFarmingTest {
    private static Set<Cell> trunk(int height) {
        Set<Cell> logs = new HashSet<>();
        for (int y = 0; y < height; y++) logs.add(new Cell(0, y, 0));
        return logs;
    }

    @Test
    void fellingOrderEndsAtBaseAndKeepsRemainderConnected() {
        Set<Cell> logs = trunk(5);
        logs.add(new Cell(1, 5, 1));
        Cell base = new Cell(0, 0, 0);
        List<Cell> order = TreeScan.fellingOrder(base, logs::contains, 64, 8, 32);
        assertEquals(6, order.size());
        assertEquals(base, order.getLast());
        assertEquals(new Cell(1, 5, 1), order.getFirst(), "diagonal branch is reached and felled first");
        for (int i = 0; i < order.size(); i++) {
            Set<Cell> standing = new HashSet<>(order.subList(i, order.size()));
            assertEquals(standing.size(), TreeScan.fellingOrder(base, standing::contains, 64, 8, 32).size(),
                "logs still standing stay connected to the base");
        }
    }

    @Test
    void fellingIsBoundedInCountSpreadAndHeight() {
        assertEquals(64, TreeScan.fellingOrder(new Cell(0, 0, 0), trunk(200)::contains, 64, 8, 300).size());
        assertEquals(11, TreeScan.fellingOrder(new Cell(0, 0, 0), trunk(200)::contains, 64, 8, 10).size());
        Set<Cell> row = new HashSet<>();
        for (int x = 0; x < 20; x++) row.add(new Cell(x, 0, 0));
        assertEquals(9, TreeScan.fellingOrder(new Cell(0, 0, 0), row::contains, 64, 8, 32).size());
        Set<Cell> below = trunk(3);
        below.add(new Cell(0, -1, 0));
        assertEquals(3, TreeScan.fellingOrder(new Cell(0, 0, 0), below::contains, 64, 8, 32).size());
        assertTrue(TreeScan.fellingOrder(new Cell(0, 0, 0), cell -> false, 64, 8, 32).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> TreeScan.fellingOrder(new Cell(0, 0, 0), cell -> true, 0, 8, 32));
    }

    @Test
    void foliageGuardRequiresLeavesTouchingALog() {
        List<Cell> logs = List.of(new Cell(0, 1, 0), new Cell(0, 0, 0));
        assertTrue(TreeScan.touchesFoliage(logs, new Cell(0, 2, 0)::equals));
        assertFalse(TreeScan.touchesFoliage(logs, new Cell(5, 5, 5)::equals));
    }

    @Test
    void breakTimingFollowsSurvivalFormula() {
        assertEquals(3, BreakTiming.attempts(2.0f, 1.0f, true), "log by hand: 60 ticks");
        assertEquals(1, BreakTiming.attempts(2.0f, 4.0f, true), "log with stone axe: 15 ticks");
        assertEquals(8, BreakTiming.attempts(1.5f, 1.0f, false), "stone by hand without a pickaxe: 150 ticks");
        assertEquals(1, BreakTiming.attempts(0f, 1.0f, false));
        assertThrows(IllegalArgumentException.class, () -> BreakTiming.attempts(-1f, 1.0f, true));
        assertThrows(IllegalArgumentException.class, () -> BreakTiming.attempts(1f, 0f, true));
    }

    @Test
    void saplingNamesMatchVanillaLogs() {
        assertEquals("oak_sapling", SaplingNames.forLog("oak_log"));
        assertEquals("dark_oak_sapling", SaplingNames.forLog("dark_oak_log"));
        assertEquals("mangrove_propagule", SaplingNames.forLog("mangrove_log"));
        assertNull(SaplingNames.forLog("crimson_stem"));
        assertNull(SaplingNames.forLog("stripped_oak_log"));
        assertNull(SaplingNames.forLog("_log"));
    }

    @Test
    void foodRunwayDividesKnownBreadByUpkeep() {
        assertEquals(4, FoodRunway.days(13, 3));
        assertEquals(0, FoodRunway.days(2, 3));
        assertEquals(-1, FoodRunway.days(5, 0));
        assertThrows(IllegalArgumentException.class, () -> FoodRunway.days(-1, 1));
        Map<String, Integer> other = new TreeMap<>(Map.of("apple", 3));
        String text = FoodRunway.describe(13, other, 3, 1, 1);
        assertTrue(text.contains("bread 13"));
        assertTrue(text.contains("apple x3"));
        assertTrue(text.contains("upkeep 3 bread/day"));
        assertTrue(text.contains("runway 4 days"));
        assertTrue(text.contains("1 citizens unloaded"));
        assertTrue(FoodRunway.describe(5, Map.of(), 2, 0, 0).contains("unlimited"));
    }

    @Test
    void newPrimitivesAreCatalogued() {
        for (String name : List.of("fell_tree", "plant_sapling", "select_tool", "harvest_plant", "breed", "shear", "milk"))
            assertTrue(PrimitiveCatalog.contains(name), name);
    }
}
