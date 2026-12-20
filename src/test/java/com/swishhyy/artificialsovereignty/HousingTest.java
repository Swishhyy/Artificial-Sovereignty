package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import com.swishhyy.artificialsovereignty.world.housing.BedProblem;
import com.swishhyy.artificialsovereignty.world.housing.BedRequirements;
import com.swishhyy.artificialsovereignty.world.housing.BedReservations;
import com.swishhyy.artificialsovereignty.world.housing.BedRules;
import com.swishhyy.artificialsovereignty.world.housing.BlockView;
import com.swishhyy.artificialsovereignty.world.housing.HousingRecord;
import com.swishhyy.artificialsovereignty.world.housing.HousingSettings;
import com.swishhyy.artificialsovereignty.world.housing.WorkRate;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class HousingTest {
    private static final BedRequirements SAFE = new BedRequirements(5, true, 0, false, 0, false, 2);
    private static final Cell FOOT = new Cell(0, 1, 0);
    private static final Cell HEAD = new Cell(0, 1, -1);

    /** Flat ground at y=0, open sky, block light 7, one north-facing bed at FOOT/HEAD. */
    private static final class FakeWorld implements BlockView {
        final Set<Cell> solid = new HashSet<>();
        final Set<Cell> hazards = new HashSet<>();
        final Set<Cell> unloaded = new HashSet<>();
        final Map<Cell, Bed> beds = new HashMap<>();
        int light = 7;
        boolean sky = true;

        FakeWorld() {
            for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) solid.add(new Cell(x, 0, z));
            beds.put(FOOT, new Bed(false, 0, -1, false));
            beds.put(HEAD, new Bed(true, 0, -1, false));
        }

        @Override public boolean loaded(Cell cell) { return !unloaded.contains(cell); }
        @Override public boolean air(Cell cell) { return !solid.contains(cell) && !beds.containsKey(cell) && !hazards.contains(cell); }
        @Override public boolean solid(Cell cell) { return solid.contains(cell); }
        @Override public boolean hazard(Cell cell) { return hazards.contains(cell); }
        @Override public Bed bed(Cell cell) { return beds.get(cell); }
        @Override public int blockLight(Cell cell) { return light; }
        @Override public boolean skyVisible(Cell cell) { return sky; }
    }

    @Test
    void wellPlacedBedIsValid() {
        assertNull(BedRules.evaluate(new FakeWorld(), FOOT, SAFE, true));
        assertEquals(HEAD, BedRules.head(new FakeWorld(), FOOT));
        assertNull(BedRules.head(new FakeWorld(), HEAD), "a head half is not a foot");
    }

    @Test
    void missingOrMismatchedHalvesFail() {
        var world = new FakeWorld();
        world.beds.remove(HEAD);
        assertEquals(BedProblem.BROKEN_HALVES, BedRules.evaluate(world, FOOT, SAFE, true));
        world.beds.put(HEAD, new BlockView.Bed(true, 1, 0, false));
        assertEquals(BedProblem.BROKEN_HALVES, BedRules.evaluate(world, FOOT, SAFE, true), "facings must match");
        world.beds.remove(FOOT);
        assertEquals(BedProblem.MISSING, BedRules.evaluate(world, FOOT, SAFE, true));
    }

    @Test
    void lightSupportHeadroomAndOccupancyAreChecked() {
        var dark = new FakeWorld();
        dark.light = 4;
        assertEquals(BedProblem.TOO_DARK, BedRules.evaluate(dark, FOOT, SAFE, true));
        var floating = new FakeWorld();
        floating.solid.remove(HEAD.offset(0, -1, 0));
        assertEquals(BedProblem.NO_SUPPORT, BedRules.evaluate(floating, FOOT, SAFE, true));
        assertNull(BedRules.evaluate(floating, FOOT, new BedRequirements(5, false, 0, false, 0, false, 2), true),
            "support is a safety rule, off when requireSafeBed is off");
        var blocked = new FakeWorld();
        blocked.solid.add(FOOT.offset(0, 1, 0));
        assertEquals(BedProblem.OBSTRUCTED, BedRules.evaluate(blocked, FOOT, SAFE, true));
        var occupied = new FakeWorld();
        occupied.beds.put(HEAD, new BlockView.Bed(true, 0, -1, true));
        assertEquals(BedProblem.OCCUPIED, BedRules.evaluate(occupied, FOOT, SAFE, true));
        assertNull(BedRules.evaluate(occupied, FOOT, SAFE, false), "an owner's recheck ignores occupancy");
    }

    @Test
    void hazardsWithinTwoBlocksFail() {
        var near = new FakeWorld();
        near.hazards.add(HEAD.offset(-2, 0, -2));
        assertEquals(BedProblem.HAZARD, BedRules.evaluate(near, FOOT, SAFE, true));
        var far = new FakeWorld();
        far.hazards.add(HEAD.offset(0, 0, -3));
        assertNull(BedRules.evaluate(far, FOOT, SAFE, true));
    }

    @Test
    void unloadedCellsAreNeverADefiniteFailure() {
        var world = new FakeWorld();
        world.unloaded.add(FOOT.offset(2, 0, 0));
        BedProblem problem = BedRules.evaluate(world, FOOT, SAFE, true);
        assertEquals(BedProblem.UNLOADED, problem);
        assertFalse(problem.definite());
        assertTrue(BedProblem.MISSING.definite());
    }

    @Test
    void optionalRoofEnclosureAndInteriorAir() {
        var open = new FakeWorld();
        assertEquals(BedProblem.NO_ROOF, BedRules.evaluate(open, FOOT, new BedRequirements(5, true, 3, false, 0, false, 2), true));
        open.solid.add(FOOT.offset(0, 3, 0));
        open.solid.add(HEAD.offset(0, 3, 0));
        assertNull(BedRules.evaluate(open, FOOT, new BedRequirements(5, true, 3, false, 0, false, 2), true));
        assertEquals(BedProblem.NO_ROOF, BedRules.evaluate(open, FOOT, new BedRequirements(5, true, 1, false, 0, false, 2), true));
        assertEquals(BedProblem.EXPOSED, BedRules.evaluate(open, FOOT, new BedRequirements(5, true, 0, true, 0, false, 2), true));
        open.sky = false;
        assertNull(BedRules.evaluate(open, FOOT, new BedRequirements(5, true, 0, true, 0, false, 2), true));

        var box = new FakeWorld();
        // Seal the two air cells above the bed in solid walls: exactly 2 interior air cells.
        for (Cell half : List.of(FOOT, HEAD))
            for (Cell side : List.of(new Cell(1, 1, 0), new Cell(-1, 1, 0), new Cell(0, 2, 0), new Cell(0, 1, 1), new Cell(0, 1, -1))) {
                Cell wall = half.offset(side.x(), side.y(), side.z());
                if (!wall.equals(FOOT.offset(0, 1, 0)) && !wall.equals(HEAD.offset(0, 1, 0))) box.solid.add(wall);
            }
        assertNull(BedRules.evaluate(box, FOOT, new BedRequirements(5, true, 0, false, 2, false, 2), true));
        assertEquals(BedProblem.CRAMPED, BedRules.evaluate(box, FOOT, new BedRequirements(5, true, 0, false, 3, false, 2), true));
        assertNull(BedRules.evaluate(new FakeWorld(), FOOT, new BedRequirements(5, true, 0, false, 200, false, 2), true),
            "open ground has plenty of connected air");
    }

    private static CitizenState citizen(String uuid, String bed, String dimension) {
        var citizen = new CitizenState();
        citizen.uuid = uuid;
        citizen.bed = bed;
        citizen.bedDimension = dimension;
        return citizen;
    }

    @Test
    void reservationsCoverKingsAndCitizensOfEveryKingdom() {
        var north = new KingdomState();
        north.kingBehavior.bed = "10";
        north.kingBehavior.bedDimension = "minecraft:overworld";
        north.workers.add(citizen("a", "20", "minecraft:overworld"));
        var south = new KingdomState();
        south.workers.add(citizen("b", "30", null));
        var reservations = BedReservations.of(List.of(north, south));
        assertTrue(reservations.reserved("minecraft:overworld", 10));
        assertTrue(reservations.reserved("minecraft:overworld", 20));
        assertFalse(reservations.reserved("minecraft:the_nether", 20));
        assertTrue(reservations.reserved("minecraft:the_nether", 30), "a bed saved without dimension is owned everywhere");
        assertFalse(BedReservations.none().reserved("minecraft:overworld", 10));
    }

    @Test
    void releasedBedCanBeReassignedButNotTwice() {
        var kingdom = new KingdomState();
        CitizenState lost = citizen("a", "20", "minecraft:overworld");
        CitizenState first = citizen("b", null, null);
        CitizenState second = citizen("c", null, null);
        kingdom.workers.addAll(List.of(lost, first, second));
        var reservations = BedReservations.of(List.of(kingdom));
        reservations.release(lost);
        assertNull(lost.bed);
        assertNull(lost.bedDimension);
        assertFalse(reservations.reserved("minecraft:overworld", 20));
        reservations.assign(first, "minecraft:overworld", 20);
        assertEquals("20", first.bed);
        assertTrue(reservations.reserved("minecraft:overworld", 20), "a second homeless citizen cannot take the same bed");
    }

    private static HousingSettings settings(int fatigueDays, boolean characteristics) {
        return new HousingSettings(0, false, 0, 0, fatigueDays, 0, characteristics, 0, 0, 0, 0, false, 0, false, 0);
    }

    @Test
    void fatigueHalvesStepsAfterTheConfiguredDays() {
        var fatigue = settings(2, false);
        assertFalse(WorkRate.fatigued(fatigue, 1));
        assertTrue(WorkRate.fatigued(fatigue, 2));
        assertEquals(8, WorkRate.steps(fatigue, 8, 8, 1, 0, 0, false));
        assertEquals(4, WorkRate.steps(fatigue, 8, 8, 2, 0, 0, false));
        assertEquals(1, WorkRate.steps(fatigue, 1, 8, 5, 0, 0, false), "never below one step");
        assertFalse(WorkRate.fatigued(settings(0, false), 1000), "off by default");
        assertEquals(8, WorkRate.steps(HousingSettings.defaults(), 8, 8, 1000, 5000, 3, true), "defaults change nothing");
    }

    @Test
    void proficiencyAndMoraleAreDeterministicAndCapped() {
        var traits = settings(0, true);
        assertEquals(100, WorkRate.proficiencyPercent(traits, 0));
        assertEquals(105, WorkRate.proficiencyPercent(traits, 50));
        assertEquals(150, WorkRate.proficiencyPercent(traits, 1_000_000), "capped");
        assertEquals(100, WorkRate.morale(traits, 0, false));
        assertEquals(50, WorkRate.morale(traits, 1, true));
        assertEquals(0, WorkRate.morale(traits, 9, true));
        assertEquals(12, WorkRate.steps(traits, 8, 16, 0, 1_000_000, 0, false), "1.5x when expert and content");
        assertEquals(8, WorkRate.steps(traits, 8, 8, 0, 1_000_000, 0, false), "never above the administrator maximum");
        assertEquals(4, WorkRate.steps(traits, 8, 8, 0, 0, 9, true), "zero morale works at half pace");
    }

    @Test
    void experienceTracksABoundedSetOfTemplates() {
        Map<String, Integer> experience = WorkRate.gain(null, "farm");
        WorkRate.gain(experience, "farm");
        assertEquals(2, experience.get("farm"));
        for (int i = 0; i < 15; i++) WorkRate.gain(experience, "t" + i);
        assertEquals(16, experience.size());
        WorkRate.gain(experience, "new");
        assertEquals(16, experience.size());
        assertTrue(experience.containsKey("farm"), "the most practised template is kept");
        assertTrue(experience.containsKey("new"));
    }

    @Test
    void settingsDefaultAndValidate() {
        var defaults = HousingSettings.defaults();
        defaults.validate();
        assertEquals(600, defaults.checkIntervalTicks());
        assertEquals(0, defaults.fatigueDays());
        assertFalse(defaults.characteristics());
        assertThrows(IllegalArgumentException.class, () -> new HousingSettings(17, false, 0, 0, 0, 0, false, 0, 0, 0, 0, false, 0, false, 0).validate());
        assertThrows(IllegalArgumentException.class, () -> new HousingSettings(0, false, 0, 50, 0, 0, false, 0, 0, 0, 0, false, 0, false, 0).validate());
        assertThrows(IllegalArgumentException.class, () -> new HousingSettings(0, false, 0, 0, 0, 0, false, 0, 400, 0, 0, false, 0, false, 0).validate());
    }

    @Test
    void housingRecordKeepsRecentProblemsAndCountsHomeless() {
        var record = new HousingRecord();
        for (int i = 0; i < 10; i++) record.problem(i, "problem " + i);
        assertEquals(6, record.problems.size());
        assertTrue(record.problems.getFirst().contains("problem 4"));
        String text = record.render(List.of(citizen("a", "1", "minecraft:overworld"), citizen("b", null, null)));
        assertTrue(text.startsWith("1 citizens housed, 1 homeless [b]"), text);
        assertTrue(text.contains("within 12 blocks"));
        assertTrue(text.contains("no bed census yet"));
        record.census(3, 4, 1, 2);
        assertTrue(record.render(List.of()).contains("4 total, 1 free and valid, 2 fail the housing rules"));
    }
}
