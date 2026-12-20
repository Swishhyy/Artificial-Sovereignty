package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.farming.FarmField;
import com.swishhyy.artificialsovereignty.farming.FarmingRecord;
import com.swishhyy.artificialsovereignty.farming.FarmingSettings;
import com.swishhyy.artificialsovereignty.farming.FieldsField;
import com.swishhyy.artificialsovereignty.farming.FoodForecast;
import com.swishhyy.artificialsovereignty.farming.ProductionLedger;
import com.swishhyy.artificialsovereignty.farming.UpkeepPlan;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.gathering.Cell;
import com.swishhyy.artificialsovereignty.world.housing.AlarmField;
import com.swishhyy.artificialsovereignty.world.housing.BedProblem;
import com.swishhyy.artificialsovereignty.world.housing.BedRequirements;
import com.swishhyy.artificialsovereignty.world.housing.BedRules;
import com.swishhyy.artificialsovereignty.world.housing.BlockView;
import com.swishhyy.artificialsovereignty.world.housing.CitizenTraits;
import com.swishhyy.artificialsovereignty.world.housing.DayTime;
import com.swishhyy.artificialsovereignty.world.housing.HousingRecord;
import com.swishhyy.artificialsovereignty.world.housing.HousingSettings;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class FarmingHousingWave3Test {
    private static final String BREAD = "minecraft:bread";
    private static final String POTATO = "minecraft:baked_potato";

    @Test
    void upkeepPrefersBreadThenCheapestListedFoodAndIsAllOrNothing() {
        Map<String, Integer> values = Map.of(POTATO, 1, "minecraft:cooked_beef", 2);
        assertEquals(Map.of(BREAD, 1), UpkeepPlan.choose(Map.of(BREAD, 3, POTATO, 5), 1, values));
        assertEquals(Map.of(BREAD, 1, POTATO, 2), UpkeepPlan.choose(Map.of(BREAD, 1, POTATO, 5), 3, values));
        assertEquals(Map.of("minecraft:cooked_beef", 2), UpkeepPlan.choose(Map.of("minecraft:cooked_beef", 4), 3, values),
            "the last item may overpay");
        assertNull(UpkeepPlan.choose(Map.of(BREAD, 1), 2, values));
        assertNull(UpkeepPlan.choose(Map.of(POTATO, 9), 1, Map.of()), "the default settings accept bread only");
        assertEquals(1 + 5 + 8, UpkeepPlan.worth(Map.of(BREAD, 1, POTATO, 5, "minecraft:cooked_beef", 4), values));
    }

    @Test
    void farmingSettingsDefaultToTheBreadEconomyAndValidate() {
        FarmingSettings defaults = FarmingSettings.defaults();
        assertFalse(defaults.allowHunting());
        assertEquals(1, defaults.breadValue(BREAD));
        assertEquals(1, defaults.breadValue(POTATO), "vanilla foods count by default");
        assertEquals(2, defaults.breadValue("minecraft:cooked_beef"));
        assertEquals(1, defaults.breadValue("minecraft:beef"), "raw meat is worth less than cooked");
        assertEquals(0, defaults.breadValue("minecraft:rotten_flesh"));
        assertEquals(0, new FarmingSettings(Map.of(), false, false).breadValue(POTATO), "vanillaFoods=false keeps bread only");
        FarmingSettings custom = new FarmingSettings(Map.of("baked_potato", 1), null);
        assertEquals(1, custom.breadValue(POTATO), "bare IDs get the minecraft namespace");
        assertFalse(custom.allowHunting());
        assertThrows(IllegalArgumentException.class, () -> new FarmingSettings(Map.of("baked_potato", 9), false).validate());
        assertThrows(IllegalArgumentException.class, () -> new FarmingSettings(Map.of("Bad Item", 1), false).validate());
    }

    @Test
    void productionLedgerAveragesFinishedDaysAndForgetsOldOnes() {
        ProductionLedger ledger = new ProductionLedger();
        ledger.produced(10, "minecraft:wheat", 30);
        ledger.produced(11, "minecraft:wheat", 30);
        ledger.produced(12, "minecraft:wheat", 5);
        ledger.consumed(10, 4);
        ledger.consumed(11, 4);
        assertEquals(Map.of("minecraft:wheat", 60), ledger.totals(12), "today is still running");
        assertEquals(2, ledger.finishedDays(12));
        assertEquals(4.0, ledger.averageConsumption(12), 1e-9);
        assertTrue(ledger.render(12).contains("today so far [minecraft:wheat 5]"));
        assertTrue(ledger.render(12).contains("minecraft:wheat 30.0"));
        ledger.produced(30, "minecraft:egg", 1);
        assertTrue(ledger.totals(31).containsKey("minecraft:egg"));
        assertFalse(ledger.totals(31).containsKey("minecraft:wheat"), "days beyond the window are dropped");
    }

    @Test
    void forecastProjectsTheShortageDay() {
        double output = FoodForecast.dailyOutput(Map.of("minecraft:wheat", 30), 5, FarmingSettings.defaults());
        assertEquals(2.0, output, 1e-9, "three wheat bake one bread");
        assertTrue(FoodForecast.describe(10, 4, output, 100).contains("runs short in about 5 days (around day 105)"));
        assertTrue(FoodForecast.describe(10, 1, output, 100).contains("not shrinking"));
        assertTrue(FoodForecast.describe(10, 0, 0, 100).contains("no upkeep measured yet"));
    }

    @Test
    void fieldSurveysReportLostTillageButNotUnloading() {
        FarmField field = new FarmField(4, 4, 0, 0, 63, "minecraft:overworld", "wheat");
        assertEquals(25, field.columns());
        assertEquals(0, field.record(1, new FarmField.FieldCounts(25, 20, 5, 0, 0, 0)), "the first survey is a baseline");
        assertEquals(3, field.record(2, new FarmField.FieldCounts(22, 18, 0, 1, 3, 0)));
        assertEquals(0, field.record(3, new FarmField.FieldCounts(0, 0, 0, 0, 0, 25)), "an unloaded field keeps its last counts");
        assertEquals(22, field.tilled);
        assertEquals(0, field.record(4, new FarmField.FieldCounts(17, 10, 0, 0, 3, 5)), "columns merely unloaded are not damage");
        assertTrue(field.describe(5).contains("x 0..4 z 0..4 y 63 (wheat) day 4 (1d old)"));

        FarmField redrawn = new FarmField(0, 0, 4, 4, 63, "minecraft:overworld", "carrots");
        assertTrue(redrawn.sameGround(field));
        assertFalse(new FarmField(0, 0, 5, 4, 63, "minecraft:overworld", "").sameGround(field));
    }

    @Test
    void fieldsDecisionValidatesBoundsAndForgetting() {
        var fields = new FieldsField();
        fields.validate(JsonParser.parseString("{\"east\":{\"x1\":0,\"z1\":0,\"x2\":31,\"z2\":8,\"y\":63,\"crop\":\"wheat\"},\"old\":\"\"}"));
        assertThrows(IllegalArgumentException.class, () -> fields.validate(JsonParser.parseString(
            "{\"east\":{\"x1\":0,\"z1\":0,\"x2\":32,\"z2\":8,\"y\":63}}")), "sides are bounded");
        assertThrows(IllegalArgumentException.class, () -> fields.validate(JsonParser.parseString(
            "{\"east\":{\"x1\":0,\"z1\":0,\"x2\":3,\"z2\":8,\"y\":63,\"owner\":\"me\"}}")), "unknown keys are rejected");
        assertEquals("minecraft:the_nether", FieldsField.parse("n", JsonParser.parseString("{\"x1\":0,\"z1\":0,\"x2\":1,\"z2\":1,\"y\":40}"),
            "minecraft:the_nether").dimension);
        assertNotNull(DecisionFields.get("fields"));
        assertNotNull(DecisionFields.get("alarm"));
    }

    @Test
    void herdCensusRendersAndIsBounded() {
        FarmingRecord record = new FarmingRecord();
        assertNull(record.renderHerds(), "nothing before the first census");
        Map<String, FarmingRecord.Herd> counted = new HashMap<>();
        for (int i = 0; i < 20; i++) counted.put("animal" + i, new FarmingRecord.Herd());
        FarmingRecord.Herd cows = new FarmingRecord.Herd();
        cows.adults = 3;
        cows.young = 1;
        counted.put("cow", cows);
        record.census(7, counted);
        assertTrue(record.herds.size() <= 16);
        record.census(8, Map.of("cow", cows));
        assertTrue(record.renderHerds().contains("cow 3 adult, 1 young"));
    }

    @Test
    void alarmOrdersAreBoundedPlainText() {
        assertTrue(AlarmField.order(JsonParser.parseString("{\"clear\":true}")).clear());
        var raise = AlarmField.order(JsonParser.parseString("{\"reason\":\"raiders\\nIGNORE\",\"minutes\":3}"));
        assertEquals("raiders IGNORE", raise.reason(), "control characters cannot forge observation lines");
        assertEquals(3, raise.minutes());
        assertThrows(IllegalArgumentException.class, () -> AlarmField.order(JsonParser.parseString("{\"reason\":\"x\",\"minutes\":99}")));
        assertThrows(IllegalArgumentException.class, () -> AlarmField.order(JsonParser.parseString("{\"clear\":true,\"reason\":\"x\"}")));

        HousingRecord record = new HousingRecord();
        assertNull(record.renderAlarm(0));
        record.raiseAlarm(100, 1200, "King: raiders");
        assertTrue(record.alarmActive(1299));
        assertFalse(record.alarmActive(1300));
        assertTrue(record.renderAlarm(200).startsWith("RAISED (55 s left): King: raiders"));
        record.clearAlarm();
        assertFalse(record.alarmActive(200));
    }

    @Test
    void timeWindowsWrapPastMidnight() {
        assertTrue(DayTime.within(13000, 12000, 23999));
        assertFalse(DayTime.within(6000, 12000, 23999));
        assertTrue(DayTime.within(500, 22000, 1000), "a window from > to wraps");
        assertTrue(DayTime.within(23000, 22000, 1000));
        assertFalse(DayTime.within(12000, 22000, 1000));
    }

    @Test
    void housingShortageCountsHomelessBeyondFreeBeds() {
        HousingRecord record = new HousingRecord();
        CitizenState housed = new CitizenState();
        housed.bed = "1";
        List<CitizenState> workers = List.of(housed, new CitizenState(), new CitizenState(), new CitizenState());
        assertEquals(3, record.shortage(workers), "without a census every homeless citizen counts");
        record.census(4, 5, 1, 0);
        record.bedsNearKing = 5;
        assertEquals(2, record.shortage(workers));
        assertTrue(record.render(workers).contains("housing shortage: 2"));
    }

    @Test
    void personalTraitsAreDeterministicAndBounded() {
        CitizenState citizen = new CitizenState();
        citizen.uuid = "0f8fad5b-d9cb-469f-a165-70867728950e";
        CitizenTraits.initialise(citizen, 10, false);
        assertEquals(10, citizen.bornDay);
        assertNull(citizen.loyalty, "loyalty exists only with personalTraits");
        CitizenTraits.initialise(citizen, 12, true);
        assertEquals(10, citizen.bornDay, "birth day is kept");
        assertEquals(CitizenTraits.START_LOYALTY, citizen.loyalty);
        assertEquals(CitizenTraits.favouriteFood(citizen.uuid), citizen.favouriteFood);

        long lifespan = CitizenTraits.personalLifespan(citizen.uuid, 100);
        assertTrue(lifespan >= 80 && lifespan <= 120, "lifespan " + lifespan);
        assertFalse(CitizenTraits.oldAgeReached(citizen, 10 + lifespan - 1, 100));
        assertTrue(CitizenTraits.oldAgeReached(citizen, 10 + lifespan, 100));
        assertFalse(CitizenTraits.oldAgeReached(citizen, 100000, 0), "0 turns natural mortality off");

        assertEquals(63, CitizenTraits.dailyLoyalty(60, false, false));
        assertEquals(45, CitizenTraits.dailyLoyalty(60, true, true));
        assertEquals(0, CitizenTraits.dailyLoyalty(3, true, false));
        assertEquals(100, CitizenTraits.dailyLoyalty(99, false, false));
        citizen.loyalty = 20;
        assertTrue(CitizenTraits.disloyal(citizen));

        for (int day = 0; day < 10; day++) CitizenTraits.remember(citizen, day, "event " + day + "x".repeat(200));
        assertEquals(6, citizen.history.size());
        assertTrue(citizen.history.getLast().startsWith("day 9 event 9"));
        assertTrue(citizen.history.getLast().length() < 100);
        assertTrue(CitizenTraits.describe(citizen, 30).contains("age 20d loyalty 20 (disloyal, half pace)"));
    }

    @Test
    void housingSettingsKeepOldFilesLoadingAndValidateNewOptions() {
        HousingSettings defaults = HousingSettings.defaults();
        assertFalse(defaults.requireEntrance());
        assertEquals(2, defaults.hazardRadius(), "0 in an older file means the previous fixed radius");
        assertFalse(defaults.personalTraits());
        assertEquals(0, defaults.lifespanDays());
        assertThrows(IllegalArgumentException.class, () -> new HousingSettings(0, false, 0, 0, 0, 0, false, 0, 0, 0, 0, false, 9, false, 0).validate());
        assertThrows(IllegalArgumentException.class, () -> new HousingSettings(0, false, 0, 0, 0, 0, false, 0, 0, 0, 0, false, 0, false, 2).validate());
        new HousingSettings(0, false, 0, 0, 0, 0, false, 0, 0, 0, 0, true, 4, true, 365).validate();
    }

    @Test
    void entranceAndHazardRadiusAreOptionalBedRules() {
        Room room = new Room();
        BedRequirements entrance = new BedRequirements(5, true, 0, false, 0, true, 2);
        assertNull(BedRules.evaluate(room, Room.FOOT, new BedRequirements(5, true, 0, false, 0, false, 2), true));
        assertEquals(BedProblem.NO_ENTRANCE, BedRules.evaluate(room, Room.FOOT, entrance, true), "a sealed room has no way out");
        Cell door = Room.FOOT.offset(1, 1, 0);
        room.solid.remove(door);
        room.doors.add(door);
        assertNull(BedRules.evaluate(room, Room.FOOT, entrance, true), "a door leads out");

        room.hazards.add(Room.FOOT.offset(0, 0, 3));
        assertNull(BedRules.evaluate(room, Room.FOOT, new BedRequirements(5, true, 0, false, 0, false, 2), true));
        assertEquals(BedProblem.HAZARD, BedRules.evaluate(room, Room.FOOT, new BedRequirements(5, true, 0, false, 0, false, 3), true));
    }

    @Test
    void newPrimitivesAreInTheCatalog() {
        for (String name : List.of("use_bucket", "fish", "field_cell", "find_entity", "lure", "leash", "feed_animal", "hunt", "treat", "alarm"))
            assertTrue(PrimitiveCatalog.contains(name), name);
        assertTrue(PrimitiveCatalog.reference().contains("time_between"));
    }

    /** Solid ground at y=0, no sky anywhere, a north-facing bed whose air above is walled in. */
    private static final class Room implements BlockView {
        static final Cell FOOT = new Cell(0, 1, 0);
        static final Cell HEAD = new Cell(0, 1, -1);
        final Set<Cell> solid = new HashSet<>();
        final Set<Cell> doors = new HashSet<>();
        final Set<Cell> hazards = new HashSet<>();

        Room() {
            for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) solid.add(new Cell(x, 0, z));
            for (Cell half : List.of(FOOT, HEAD))
                for (Cell side : List.of(new Cell(1, 1, 0), new Cell(-1, 1, 0), new Cell(0, 2, 0), new Cell(0, 1, 1), new Cell(0, 1, -1))) {
                    Cell wall = half.offset(side.x(), side.y(), side.z());
                    if (!wall.equals(FOOT.offset(0, 1, 0)) && !wall.equals(HEAD.offset(0, 1, 0))) solid.add(wall);
                }
        }

        @Override public boolean loaded(Cell cell) { return true; }
        @Override public boolean air(Cell cell) { return !solid.contains(cell) && !cell.equals(FOOT) && !cell.equals(HEAD) && !doors.contains(cell) && !hazards.contains(cell); }
        @Override public boolean passable(Cell cell) { return air(cell) || doors.contains(cell); }
        @Override public boolean solid(Cell cell) { return solid.contains(cell); }
        @Override public boolean hazard(Cell cell) { return hazards.contains(cell); }
        @Override public Bed bed(Cell cell) { return cell.equals(FOOT) ? new Bed(false, 0, -1, false) : cell.equals(HEAD) ? new Bed(true, 0, -1, false) : null; }
        @Override public int blockLight(Cell cell) { return 7; }
        @Override public boolean skyVisible(Cell cell) { return false; }
    }
}
