package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import com.swishhyy.artificialsovereignty.world.gathering.ToolWear;
import com.swishhyy.artificialsovereignty.world.gathering.TreeScan;
import com.swishhyy.artificialsovereignty.world.mining.CaveHops;
import com.swishhyy.artificialsovereignty.world.mining.ExtractionSites;
import com.swishhyy.artificialsovereignty.world.mining.ShaftPlanner;
import com.swishhyy.artificialsovereignty.world.mining.SitesField;
import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GatheringMiningWave3Test {
    private static final Cell ORIGIN = new Cell(0, 64, 0);

    @Test
    void tunnelDigsTopFirstFromTheCellBehind() {
        List<ShaftPlanner.Dig> digs = ShaftPlanner.tunnel(ORIGIN, ShaftPlanner.step("east"), 3, 2);
        assertEquals(6, digs.size());
        assertEquals(new ShaftPlanner.Dig(new Cell(1, 65, 0), ORIGIN, false), digs.get(0));
        assertEquals(new ShaftPlanner.Dig(new Cell(1, 64, 0), ORIGIN, true), digs.get(1));
        assertEquals(new Cell(2, 64, 0), digs.get(4).stand());
        assertTrue(digs.get(5).floor());
    }

    @Test
    void staircaseDescendsOnePerStepWithHeadroom() {
        List<ShaftPlanner.Dig> digs = ShaftPlanner.staircase(ORIGIN, ShaftPlanner.step("north"), 2);
        assertEquals(6, digs.size());
        assertEquals(List.of(new Cell(0, 65, -1), new Cell(0, 64, -1), new Cell(0, 63, -1)),
            digs.subList(0, 3).stream().map(ShaftPlanner.Dig::cell).toList());
        assertEquals(new Cell(0, 63, -1), digs.get(3).stand(), "the second step is dug standing on the first");
        assertEquals(new Cell(0, 62, -2), digs.get(5).cell());
    }

    @Test
    void branchMineDigsBothSidesAtEachSpacing() {
        List<ShaftPlanner.Dig> digs = ShaftPlanner.branchMine(ORIGIN, ShaftPlanner.step("south"), 4, 2, 3, 2);
        // 4 main slices + 2 junctions * 2 sides * 3 slices, 2 blocks each.
        assertEquals((4 + 2 * 2 * 3) * 2, digs.size());
        Set<Cell> cells = new HashSet<>();
        digs.forEach(dig -> assertTrue(cells.add(dig.cell()), "no block is planned twice"));
        assertTrue(cells.contains(new Cell(3, 64, 2)) && cells.contains(new Cell(-3, 64, 2)), "branches at the first junction");
        assertFalse(cells.contains(new Cell(1, 64, 1)), "no branch off a non-junction slice");
        assertEquals(new Cell(0, 64, 2), digs.get(4).stand(), "branch starts from the junction");
    }

    @Test
    void shaftArgumentsAreBounded() {
        assertThrows(IllegalArgumentException.class, () -> ShaftPlanner.step("up"));
        assertThrows(IllegalArgumentException.class, () -> ShaftPlanner.tunnel(ORIGIN, ShaftPlanner.step("east"), 65, 2));
        assertThrows(IllegalArgumentException.class, () -> ShaftPlanner.tunnel(ORIGIN, ShaftPlanner.step("east"), 4, 4));
        assertThrows(IllegalArgumentException.class, () -> ShaftPlanner.staircase(ORIGIN, ShaftPlanner.step("east"), 49));
        assertThrows(IllegalArgumentException.class, () -> ShaftPlanner.branchMine(ORIGIN, ShaftPlanner.step("east"), 64, 2, 32, 3),
            "oversized branch mines are refused");
    }

    @Test
    void caveHopsPreferNovelDeeperSpots() {
        List<Cell> visited = List.of(ORIGIN);
        Cell near = new Cell(2, 64, 0), far = new Cell(8, 64, 0), farDeeper = new Cell(0, 56, 0);
        assertEquals(far, CaveHops.choose(List.of(near, far), visited, 4));
        assertEquals(farDeeper, CaveHops.choose(List.of(far, farDeeper), visited, 4), "ties go deeper");
        assertNull(CaveHops.choose(List.of(near), visited, 4), "nothing new within reach is a dead end");
        assertNull(CaveHops.choose(List.of(far), List.of(ORIGIN, new Cell(7, 64, 0)), 4));
    }

    @Test
    void sitesTrackYieldDepletionAndAbandonment() {
        ExtractionSites sites = new ExtractionSites();
        ExtractionSites.Site site = site("minecraft:iron_ore");
        sites.define("north", site);
        ExtractionSites.recordMined(site, "minecraft:stone", false, 3);
        ExtractionSites.recordMined(site, "minecraft:iron_ore", true, 3);
        assertEquals(2, site.blocksMined);
        assertEquals(1, site.resourceMined);
        ExtractionSites.recordSurvey(site, 0, 4);
        assertEquals(ExtractionSites.Status.DEPLETED, site.status);
        assertThrows(IllegalArgumentException.class, () -> sites.workable("north"), "depleted sites refuse work");
        ExtractionSites.recordSurvey(site, 5, 5);
        assertEquals(ExtractionSites.Status.ACTIVE, site.status, "a survey seeing resource reactivates the site");
        sites.setStatus("north", ExtractionSites.Status.ABANDONED);
        ExtractionSites.recordSurvey(site, 5, 6);
        assertEquals(ExtractionSites.Status.ABANDONED, site.status, "only the King lifts abandonment");
        assertTrue(sites.render(6).contains("north (mine minecraft:iron_ore) 1,12,1 abandoned, mined 2 blocks / 1 resource"));

        ExtractionSites.Site anyOre = site(null);
        assertTrue(anyOre.matches("minecraft:coal_ore", true));
        assertFalse(anyOre.matches("minecraft:stone", false));
        for (int i = 1; i < ExtractionSites.MAX_SITES; i++) sites.define("s" + i, site(null));
        assertThrows(IllegalArgumentException.class, () -> sites.define("overflow", site(null)));
    }

    @Test
    void sitesFieldValidatesShapes() {
        var orders = SitesField.parse(JsonParser.parseString("""
            {"north":{"kind":"mine","x":1,"y":12,"z":-3,"resource":"iron_ore","note":"branch"},"old":"abandoned","gone":""}"""),
            "minecraft:overworld", 7);
        assertEquals(3, orders.size());
        assertEquals("minecraft:iron_ore", orders.get(0).site().resource);
        assertEquals("minecraft:overworld", orders.get(0).site().dimension);
        assertEquals(ExtractionSites.Status.ABANDONED, orders.get(1).status());
        assertTrue(orders.get(2).forget());
        SitesField field = new SitesField();
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("{\"a\":\"finished\"}")));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("{\"a\":{\"x\":1,\"y\":2,\"z\":3}}")),
            "kind is required");
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString(
            "{\"a\":{\"kind\":\"mine\",\"x\":1.5,\"y\":2,\"z\":3}}")));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString(
            "{\"a\":{\"kind\":\"mine\",\"x\":1,\"y\":2,\"z\":3,\"command\":\"op\"}}")));
        assertNotNull(DecisionFields.get(SitesField.NAME));
    }

    @Test
    void toolWearReportsRemainingDurability() {
        assertEquals(40, ToolWear.percentLeft(150, 250));
        assertEquals("iron_pickaxe 40% (100/250)", ToolWear.describe("iron_pickaxe", 150, 250));
        assertNull(ToolWear.describe("dirt", 0, 0));
        assertTrue(ToolWear.nearlyBroken(5, true));
        assertFalse(ToolWear.nearlyBroken(6, true));
        assertFalse(ToolWear.nearlyBroken(0, false), "items without durability never wear out");
    }

    @Test
    void leavesAroundTheTreeAreFoundNearestFirstAndBounded() {
        List<Cell> logs = List.of(new Cell(0, 0, 0), new Cell(0, 1, 0));
        Set<Cell> leaves = Set.of(new Cell(1, 1, 0), new Cell(2, 1, 0), new Cell(3, 1, 0), new Cell(9, 9, 9));
        List<Cell> found = TreeScan.foliage(logs, leaves::contains, 2, 10);
        assertEquals(List.of(new Cell(1, 1, 0), new Cell(2, 1, 0)), found, "depth bounds the search; unconnected leaves are ignored");
        assertEquals(1, TreeScan.foliage(logs, leaves::contains, 6, 1).size());
    }

    @Test
    void miningPrimitivesAreInTheCatalog() {
        for (String name : List.of("mine_tunnel", "mine_staircase", "branch_mine", "explore_cave", "survey_site"))
            assertTrue(PrimitiveCatalog.contains(name), name);
        assertTrue(PrimitiveCatalog.reference().contains("tool_durability_below"));
        assertTrue(PrimitiveCatalog.reference().contains("clear_leaves=true"));
    }

    private static ExtractionSites.Site site(String resource) {
        ExtractionSites.Site site = new ExtractionSites.Site();
        site.kind = "mine";
        site.x = 1;
        site.y = 12;
        site.z = 1;
        site.dimension = "minecraft:overworld";
        site.resource = resource;
        return site;
    }
}
