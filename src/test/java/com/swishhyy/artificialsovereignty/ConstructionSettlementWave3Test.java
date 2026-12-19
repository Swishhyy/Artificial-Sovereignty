package com.swishhyy.artificialsovereignty;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.behavior.Blueprint.Part;
import com.swishhyy.artificialsovereignty.behavior.Blueprint.Placement;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.construction.BlueprintExpansion;
import com.swishhyy.artificialsovereignty.construction.BlueprintExpansion.Options;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionRecords;
import com.swishhyy.artificialsovereignty.construction.ConstructionSettings;
import com.swishhyy.artificialsovereignty.construction.ExitRules;
import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.construction.Orientation;
import com.swishhyy.artificialsovereignty.construction.Outpost;
import com.swishhyy.artificialsovereignty.construction.OutpostsField;
import com.swishhyy.artificialsovereignty.construction.PathStamp;
import com.swishhyy.artificialsovereignty.construction.ProjectsField;
import com.swishhyy.artificialsovereignty.construction.Scaffolding;
import com.swishhyy.artificialsovereignty.construction.StructureSupport;
import com.swishhyy.artificialsovereignty.construction.Zone;
import com.swishhyy.artificialsovereignty.construction.ZoneRules;
import com.swishhyy.artificialsovereignty.construction.ZonesField;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class ConstructionSettlementWave3Test {
    private static Placement block(int x, int y, int z, String item) {
        return new Placement(x, y, z, item, null);
    }

    private static Part part(String blueprint, int x, int rotation, String repeat, int dx, Map<String, String> params) {
        return new Part(blueprint, x, 0, 0, rotation, null, repeat, dx, 0, 0, params);
    }

    private static Map<String, Blueprint> library(Blueprint... blueprints) {
        Map<String, Blueprint> library = new HashMap<>();
        for (Blueprint blueprint : blueprints) library.put(blueprint.id(), blueprint);
        return library;
    }

    private static Placement at(Blueprint design, int x, int y, int z) {
        return design.blocks().stream().filter(p -> p.x() == x && p.y() == y && p.z() == z).findFirst().orElse(null);
    }

    @Test void parametersFillMaterialsAndRepeatCounts() {
        var post = new Blueprint("post", List.of(block(0, 0, 0, "$wood"), block(0, 1, 0, "$wood")), Map.of("wood", "oak_log"), null);
        var fence = new Blueprint("fence", null, Map.of("wood", "spruce_log", "posts", "3"),
            List.of(part("post", 0, 0, "$posts", 2, Map.of("wood", "$wood"))));
        Blueprint.validate(post);
        Blueprint.validate(fence);
        var defaults = BlueprintExpansion.expand(library(post, fence), "fence", Options.DEFAULT);
        assertEquals(6, defaults.blocks().size());
        assertEquals("spruce_log", at(defaults, 4, 1, 0).item());
        var custom = BlueprintExpansion.expand(library(post, fence), "fence", new Options(Map.of("wood", "birch_log", "posts", "5"), 1, Map.of()));
        assertEquals(10, custom.blocks().size());
        assertEquals("birch_log", at(custom, 8, 0, 0).item());
        assertThrows(IllegalArgumentException.class, () -> BlueprintExpansion.expand(library(post, fence), "fence",
            new Options(Map.of("posts", "oak_planks"), 1, Map.of())), "a number param cannot take an item");
        assertThrows(IllegalArgumentException.class, () -> BlueprintExpansion.expand(library(post, fence), "fence",
            new Options(Map.of("colour", "red"), 1, Map.of())), "undeclared params are rejected");
    }

    @Test void partsTurnAndLaterBlocksReplaceEarlierOnes() {
        var stair = new Blueprint("stair", List.of(new Placement(0, 0, -1, "oak_stairs", "north")));
        var hall = new Blueprint("hall", List.of(block(0, 0, 0, "stone"), block(1, 0, 0, "stone")), null,
            List.of(part("stair", 1, 90, null, 0, null)));
        var design = BlueprintExpansion.expand(library(stair, hall), "hall", Options.DEFAULT);
        // Rotated 90 degrees: relative (0,-1) becomes (1,0), shifted by x=1, so it lands at x=2.
        assertEquals("east", at(design, 2, 0, 0).facing());
        var door = new Blueprint("door", List.of(block(0, 0, 0, "air_gap")));
        var wall = new Blueprint("wall", List.of(block(0, 0, 0, "stone")), null, List.of(part("door", 0, 0, null, 0, null)));
        assertEquals("air_gap", BlueprintExpansion.expand(library(door, wall), "wall", Options.DEFAULT).blocks().getFirst().item());
    }

    @Test void expansionIsBoundedAgainstCyclesAndSize() {
        var a = new Blueprint("a", List.of(block(0, 0, 0, "stone")), null, List.of(part("b", 1, 0, null, 0, null)));
        var b = new Blueprint("b", List.of(block(0, 0, 0, "stone")), null, List.of(part("a", 1, 0, null, 0, null)));
        assertThrows(IllegalArgumentException.class, () -> BlueprintExpansion.expand(library(a, b), "a", Options.DEFAULT));
        List<Placement> slab = new ArrayList<>();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) slab.add(block(x, 0, z, "stone"));
        var big = new Blueprint("big", slab);
        assertThrows(IllegalArgumentException.class, () -> BlueprintExpansion.expand(library(big), "big", new Options(Map.of(), 2, Map.of())),
            "256 blocks at scale 2 exceed the expanded cap");
        assertThrows(IllegalArgumentException.class, () -> BlueprintExpansion.expand(library(), "missing", Options.DEFAULT));
    }

    @Test void scaleMakesCubesAndSubstituteSwapsMaterials() {
        var pillar = new Blueprint("pillar", List.of(block(0, 0, 0, "minecraft:oak_planks"), block(0, 1, 0, "cobblestone")));
        var scaled = BlueprintExpansion.expand(library(pillar), "pillar", new Options(Map.of(), 2, Map.of("oak_planks", "spruce_planks")));
        assertEquals(16, scaled.blocks().size());
        assertEquals(Map.of("spruce_planks", 8, "cobblestone", 8), Materials.of(scaled.blocks()));
        assertNotNull(at(scaled, 1, 3, 1));
        assertThrows(IllegalArgumentException.class, () -> new Options(Map.of(), 4, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new Options(Map.of(), 1, Map.of("oak_planks", "12")));
    }

    @Test void primitiveArgsParseIntoExpansionOptions() {
        var options = Options.fromArgs(Map.of("scale", "2", "params", "wood=birch_log, posts=4", "substitute", "stone=minecraft:andesite"));
        assertEquals(2, options.scale());
        assertEquals(Map.of("wood", "birch_log", "posts", "4"), options.params());
        assertEquals(Map.of("stone", "minecraft:andesite"), options.substitute());
        assertEquals(Options.DEFAULT, Options.fromArgs(Map.of()));
        for (var bad : List.of(Map.of("scale", "big"), Map.of("params", "wood"), Map.of("substitute", "a=b=c")))
            assertThrows(IllegalArgumentException.class, () -> Options.fromArgs(bad), bad.toString());
    }

    @Test void blueprintValidationCoversParamsAndParts() {
        assertThrows(IllegalArgumentException.class, () -> Blueprint.validate(new Blueprint("x", List.of(block(0, 0, 0, "$undeclared")))));
        assertThrows(IllegalArgumentException.class, () -> Blueprint.validate(new Blueprint("x", null, null, List.of(part("x", 0, 0, null, 0, null)))));
        assertThrows(IllegalArgumentException.class, () -> Blueprint.validate(new Blueprint("x", null, null, List.of(part("y", 0, 45, null, 0, null)))));
        assertThrows(IllegalArgumentException.class, () -> Blueprint.validate(new Blueprint("x", null, Map.of("n", "oak_log"),
            List.of(part("y", 0, 0, "$n", 1, null)))), "repeat must reference a number param");
        assertDoesNotThrow(() -> Blueprint.validate(new Blueprint("x", null, null, List.of(part("y", 0, 0, "4", 1, null)))));
        var loaded = new Gson().fromJson("{\"id\":\"f\",\"params\":{\"n\":3},\"parts\":[{\"blueprint\":\"p\",\"repeat\":\"$n\",\"dx\":2}]}", Blueprint.class);
        assertDoesNotThrow(() -> Blueprint.validate(loaded));
        assertEquals("3", loaded.params().get("n"));
        assertEquals("cannot expand", Materials.summary(Map.of("f", loaded)).substring(3, 16), "unknown parts are reported, not thrown");
    }

    @Test void pathsStampCrossSectionsAlongTheirDirection() {
        var road = new Blueprint("road", List.of(block(-1, 0, 0, "gravel"), block(0, 0, 0, "gravel"), block(1, 0, 0, "gravel")));
        var stamped = PathStamp.stamp(road, List.of(new int[] {10, 64, 5}, new int[] {14, 64, 5}));
        assertEquals(15, stamped.blocks().size(), "5 centre cells, 3 wide");
        assertNotNull(at(stamped, 4, 0, 1), "travelling east, the road's width runs along z");
        var corner = PathStamp.cells(List.of(new int[] {0, 0, 0}, new int[] {3, 3, 0}, new int[] {3, 3, -2}));
        assertEquals(6, corner.size());
        assertEquals(0, corner.getLast().rotation(), "the last leg heads north");
        assertEquals(3, corner.get(3).y(), "height is interpolated");
        assertThrows(IllegalArgumentException.class, () -> PathStamp.cells(List.of(new int[] {0, 0, 0}, new int[] {0, 5, 0})));
        assertThrows(IllegalArgumentException.class, () -> PathStamp.cells(List.of(new int[] {0, 0, 0}, new int[] {600, 0, 0})));
    }

    @Test void structureSupportFindsFloatingAndFallingBlocks() {
        var wall = List.of(new StructureSupport.Block(0, 0, 0, false), new StructureSupport.Block(0, 1, 0, false),
            new StructureSupport.Block(1, 1, 0, false));
        assertTrue(StructureSupport.unsupported(wall, b -> false).isEmpty(), "an overhang attached to a wall stands");
        var floating = List.of(new StructureSupport.Block(0, 0, 0, false), new StructureSupport.Block(5, 3, 0, false));
        assertEquals(1, StructureSupport.unsupported(floating, b -> false).size());
        assertTrue(StructureSupport.unsupported(floating, b -> b.x() == 5).isEmpty(), "existing ground under it counts");
        var sand = List.of(new StructureSupport.Block(0, 0, 0, false), new StructureSupport.Block(0, 1, 0, false),
            new StructureSupport.Block(1, 1, 0, true));
        assertEquals(1, StructureSupport.unsupported(sand, b -> false).size(), "sand beside a block still falls");
    }

    @Test void scaffoldRampsClimbToReachAndRespectTheCap() {
        Scaffolding.Cells flat = new Scaffolding.Cells() {
            @Override public boolean free(int x, int y, int z) { return y >= 0; }
            @Override public boolean scaffold(int x, int y, int z) { return false; }
            @Override public int standY(int x, int z, int fromY) { return 0; }
        };
        var ramp = Scaffolding.ramp(0, 5, 0, flat, 8);
        assertEquals(3, ramp.size());
        assertArrayEquals(new int[] {0, 2, 1}, ramp.getLast(), "the top step stands beside the target");
        assertTrue(Scaffolding.ramp(0, 5, 0, flat, 2).isEmpty());
    }

    @Test void exitRulesKeepAWayOut() {
        Set<String> solid = Set.of("1,0,0", "-1,0,0", "0,0,1", "1,1,0", "-1,1,0", "0,1,1");
        ExitRules.Space space = (x, y, z) -> !solid.contains(x + "," + y + "," + z);
        assertTrue(ExitRules.hasExit(space, 0, 0, 0));
        assertFalse(ExitRules.hasExit(ExitRules.filled(space, 0, 0, -1), 0, 0, 0));
    }

    @Test void zonesConstrainProjects() {
        Map<String, Zone> zones = Map.of("market", Zone.between("lot", 10, 10, 0, 0, null),
            "high_street", Zone.between("road", 0, 20, 30, 22, "main road"), "park", Zone.between("no_build", 40, 40, 50, 50, null));
        List<int[]> inMarket = List.of(new int[] {1, 1}, new int[] {9, 9});
        assertDoesNotThrow(() -> ZoneRules.check("p", inMarket, zones, "market", false));
        assertThrows(IllegalArgumentException.class, () -> ZoneRules.check("p", List.of(new int[] {11, 1}), zones, "market", false));
        assertThrows(IllegalArgumentException.class, () -> ZoneRules.check("p", List.of(new int[] {5, 21}), zones, null, false));
        assertDoesNotThrow(() -> ZoneRules.check("p", List.of(new int[] {5, 21}), zones, null, true));
        assertThrows(IllegalArgumentException.class, () -> ZoneRules.check("p", List.of(new int[] {45, 45}), zones, null, true));
        assertThrows(IllegalArgumentException.class, () -> ZoneRules.check("p", inMarket, zones, "high_street", false));
        assertThrows(IllegalArgumentException.class, () -> Zone.between("farm", 0, 0, 1, 1, null));
        assertThrows(IllegalArgumentException.class, () -> Zone.between("lot", 0, 0, 300, 1, null));
    }

    @Test void settlementFieldsParseStrictly() {
        var zones = ZonesField.parse(JsonParser.parseString(
            "{\"set\":{\"market\":{\"kind\":\"lot\",\"x1\":5,\"z1\":0,\"x2\":0,\"z2\":4,\"purpose\":\"market\"}},\"remove\":[\"old\"]}"));
        assertEquals(new Zone("lot", 0, 0, 5, 4, "market"), zones.set().get("market"));
        assertEquals(List.of("old"), zones.remove());
        for (String bad : List.of("{\"set\":{\"a\":{\"kind\":\"lot\",\"x1\":0,\"z1\":0,\"x2\":1}}}",
            "{\"set\":{\"a\":{\"kind\":\"castle\",\"x1\":0,\"z1\":0,\"x2\":1,\"z2\":1}}}", "{\"add\":{}}"))
            assertThrows(IllegalArgumentException.class, () -> ZonesField.parse(JsonParser.parseString(bad)), bad);
        var outposts = OutpostsField.parse(JsonParser.parseString(
            "{\"establish\":{\"iron_camp\":{\"x\":300,\"z\":-40,\"radius\":16,\"purpose\":\"iron mine\"}},\"abandon\":[\"old\"]}"));
        assertEquals(new OutpostsField.Establish(300, -40, 16, "iron mine"), outposts.establish().get("iron_camp"));
        for (String bad : List.of("{\"establish\":{\"a\":{\"x\":0,\"z\":0,\"radius\":2}}}",
            "{\"establish\":{\"a\":{\"x\":0,\"z\":0,\"radius\":8,\"purpose\":\"<script>\"}}}"))
            assertThrows(IllegalArgumentException.class, () -> OutpostsField.parse(JsonParser.parseString(bad)), bad);
        assertTrue(Outpost.overlaps(0, 0, 8, 16, 0, 8));
        assertFalse(Outpost.overlaps(0, 0, 8, 17, 0, 8));
        assertNotNull(DecisionFields.get(ZonesField.NAME));
        assertNotNull(DecisionFields.get(OutpostsField.NAME));
    }

    @Test void projectOrdersParsePathsRevisionsExtensionsAndDemolition() {
        var orders = ProjectsField.parse(JsonParser.parseString("{\"create\":[{\"id\":\"road\",\"blueprint\":\"lane\",\"path\":[[0,64,0],[20,64,0]],"
            + "\"purpose\":\"high street\",\"owner\":\"builders\",\"zone\":\"street\",\"scale\":2,\"params\":{\"top\":\"gravel\"},"
            + "\"substitute\":{\"gravel\":\"dirt_path\"}}],\"revise\":[{\"id\":\"hall\",\"blueprint\":\"hall2\"}],"
            + "\"extend\":[{\"id\":\"hall\",\"blueprint\":\"wing\",\"x\":6,\"y\":0,\"z\":0,\"rotation\":90}],\"demolish\":[\"shed\"]}"));
        var road = orders.create().getFirst();
        assertEquals(2, road.path().size());
        assertEquals(0, road.x());
        assertEquals(2, road.design().scale());
        assertEquals("high street", road.purpose());
        assertEquals(new Orientation(90, "none"), orders.extend().getFirst().orientation());
        assertEquals(List.of("shed"), orders.demolish());
        for (String bad : List.of("{\"create\":[{\"id\":\"r\",\"blueprint\":\"l\",\"path\":[[0,64,0],[9,64,0]],\"x\":0}]}",
            "{\"create\":[{\"id\":\"r\",\"blueprint\":\"l\",\"path\":[[0,64,0]]}]}",
            "{\"create\":[{\"id\":\"r\",\"blueprint\":\"l\",\"x\":0,\"y\":0,\"z\":0,\"scale\":4}]}",
            "{\"create\":[{\"id\":\"r\",\"blueprint\":\"l\",\"x\":0,\"y\":0,\"z\":0,\"substitute\":{\"stone\":\"7\"}}]}",
            "{\"revise\":[{\"id\":\"r\",\"blueprint\":\"l\",\"x\":1}]}"))
            assertThrows(IllegalArgumentException.class, () -> ProjectsField.parse(JsonParser.parseString(bad)), bad);
    }

    @Test void redesignKeepsSiteAndResetsProgress() {
        var project = new ConstructionProject("hall", new Blueprint("a", List.of(block(0, 0, 0, "stone"))), 5, 64, 5,
            "minecraft:overworld", Orientation.NONE, null, 1);
        project.complete = true;
        project.temporary().add(42L);
        project.redesign(new Blueprint("b", List.of(block(0, 0, 0, "stone"), block(0, 1, 0, "stone"))));
        assertFalse(project.complete);
        assertEquals(2, project.total());
        assertEquals(Map.of("stone", 2), project.missing);
        assertEquals(List.of(42L), project.temporary, "standing scaffolding stays tracked");
        assertEquals(1, project.footprint().size());
    }

    @Test void settingsValidateAndOldRecordsLoad() {
        var defaults = ConstructionSettings.defaults();
        assertDoesNotThrow(defaults::validate);
        assertThrows(IllegalArgumentException.class, () -> new ConstructionSettings(99, null, null, null).validate());
        assertThrows(IllegalArgumentException.class, () -> new ConstructionSettings(null, 2, null, null).validate());
        assertThrows(IllegalArgumentException.class, () -> new ConstructionSettings(null, null, null, 500).validate());
        var old = new Gson().fromJson("{\"projects\":{}}", ConstructionRecords.class);
        assertNull(old.zones);
        assertFalse(ConstructionRecords.inOutpost(old, 0, 0));
        old.outposts().put("camp", new Outpost(100, 100, 8, null, 1));
        assertTrue(ConstructionRecords.inOutpost(old, 108, 92));
        assertFalse(ConstructionRecords.inOutpost(old, 109, 100));
        assertTrue(old.settlementSummary().contains("camp at 100,100 radius 8"));
    }

    @Test void newPrimitivesAreInTheCatalog() {
        assertTrue(PrimitiveCatalog.names().containsAll(List.of("prepare_site", "demolish_project", "operate")));
    }
}
