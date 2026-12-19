package com.swishhyy.artificialsovereignty;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.military.Accord;
import com.swishhyy.artificialsovereignty.military.Alert;
import com.swishhyy.artificialsovereignty.military.Area;
import com.swishhyy.artificialsovereignty.military.Formation;
import com.swishhyy.artificialsovereignty.military.FriendlyFire;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.MilitaryOrders;
import com.swishhyy.artificialsovereignty.military.Platoon;
import com.swishhyy.artificialsovereignty.military.Prisoner;
import com.swishhyy.artificialsovereignty.military.Siege;
import com.swishhyy.artificialsovereignty.military.Sighting;
import com.swishhyy.artificialsovereignty.military.Squad;
import com.swishhyy.artificialsovereignty.military.Territory;
import com.swishhyy.artificialsovereignty.military.WarfareSettings;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.military.MilitaryHandler;
import com.swishhyy.artificialsovereignty.world.succession.Claimants;
import com.swishhyy.artificialsovereignty.world.succession.Realignment;
import com.swishhyy.artificialsovereignty.world.succession.ReservedSlots;
import com.swishhyy.artificialsovereignty.world.succession.Succession;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionField;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionLine;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionMode;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class MilitarySuccessionWave3Test {
    private static final String KING = "00000000-0000-0000-0000-000000000099";
    private static final String A = "00000000-0000-0000-0000-00000000000a";
    private static final String B = "00000000-0000-0000-0000-00000000000b";
    private static final String C = "00000000-0000-0000-0000-00000000000c";
    private static final String D = "00000000-0000-0000-0000-00000000000d";

    private static KingdomState kingdom(String king, String... workers) {
        KingdomState kingdom = new KingdomState();
        kingdom.kingUuid = king;
        kingdom.kingBehavior.uuid = king;
        for (String uuid : workers) {
            CitizenState citizen = new CitizenState();
            citizen.uuid = uuid;
            kingdom.workers.add(citizen);
        }
        return kingdom;
    }

    private static MilitaryOrders orders(String json) {
        return MilitaryOrders.parse(JsonParser.parseString(json));
    }

    private static String chosen(SuccessionMode mode, KingdomState kingdom) {
        var choice = SuccessionLine.of(mode, "k", kingdom).choose(uuid -> true, 0, 1200);
        assertEquals(SuccessionLine.Outcome.PROMOTE, choice.outcome());
        return choice.heir();
    }

    /** No citizen UUID appears twice across kingdoms, and no King is also listed as a citizen. */
    private static void assertNoDuplicates(KingdomState... kingdoms) {
        Set<String> seen = new HashSet<>();
        for (KingdomState kingdom : kingdoms) {
            if (kingdom.kingUuid != null) assertTrue(seen.add(kingdom.kingUuid), "King listed twice: " + kingdom.kingUuid);
            for (CitizenState worker : kingdom.workers) assertTrue(seen.add(worker.uuid), "citizen listed twice: " + worker.uuid);
        }
    }

    @Test void formationSlotsAreDistinctAndBehindTheLeader() {
        for (Formation.Shape shape : Formation.Shape.values()) {
            Formation formation = new Formation(shape.id(), 2);
            Set<Formation.Offset> slots = new HashSet<>();
            for (int i = 0; i < 5; i++) slots.add(formation.slot(i, 5));
            assertEquals(5, slots.size(), shape + " gives every follower its own slot");
        }
        assertEquals(new Formation.Offset(0, 2), new Formation("column", 2).slot(0, 3));
        assertEquals(new Formation.Offset(0, 6), new Formation("column", 2).slot(2, 3));
        assertEquals(new Formation.Offset(-2, 2), new Formation("line", 2).slot(0, 3));
        assertEquals(new Formation.Offset(2, 2), new Formation("wedge", 2).slot(1, 3));
        assertThrows(IllegalArgumentException.class, () -> Formation.shape("square"));
        assertThrows(IllegalArgumentException.class, () -> new Formation("line", 2).slot(3, 3));
    }

    @Test void territoryFollowsCessionsAndAnnexations() {
        Military military = new Military();
        assertTrue(Territory.contains(null, true, "minecraft:overworld", 0, 0));
        military.ceded.add(new Area(10, 10, 4, "minecraft:overworld", "king_b"));
        military.annexed.add(new Area(100, 100, 4, "minecraft:overworld", "king_c"));
        assertFalse(Territory.contains(military, true, "minecraft:overworld", 12, 14), "ceded square");
        assertTrue(Territory.contains(military, true, "minecraft:overworld", 15, 10), "outside the ceded square");
        assertTrue(Territory.contains(military, false, "minecraft:overworld", 104, 96), "annexed square corner");
        assertFalse(Territory.contains(military, false, "minecraft:the_nether", 100, 100), "other dimension");
    }

    @Test void siegesLapseAndOccupationNeedsAHeldSeat() {
        Siege siege = Siege.begin(1000);
        assertTrue(siege.lapsed(1000));
        siege.hold(A, 1000);
        assertEquals(1, siege.active(1000 + Siege.LAPSE_TICKS));
        assertTrue(siege.lapsed(1001 + Siege.LAPSE_TICKS));
        siege.occupy(true, 2000);
        siege.occupy(true, 3000);
        assertEquals(2000, siege.occupiedSince, "occupation keeps its start");
        siege.occupy(false, 3500);
        assertEquals(-1, siege.occupiedSince, "a defender in sight ends it");
    }

    @Test void alertsIntelAndAccordsAreBounded() {
        Military military = new Military();
        military.raise(new Alert(A, null, 0, 64, 0, "minecraft:overworld", 2, 0));
        military.raise(new Alert(A, null, 5, 64, 5, "minecraft:overworld", 3, 10));
        assertEquals(1, military.alerts.size(), "one live alert per caller");
        assertEquals(3, military.latestAlert(10).threats());
        assertNull(military.latestAlert(10 + Alert.LIFETIME_TICKS + 1));
        for (int i = 0; i < 20; i++) military.raise(new Alert("caller-" + i, null, 0, 0, 0, "d", 1, 20));
        assertEquals(Military.MAX_ALERTS, military.alerts.size());
        for (int i = 0; i < 20; i++) military.report(new Sighting(i, A, 0, 0, "d", "x"));
        assertEquals(Military.MAX_INTEL, military.intel.size());
        for (int i = 0; i < 12; i++) {
            Accord accord = new Accord();
            accord.id = "a" + i;
            accord.status = i < 10 ? Accord.Status.REJECTED : Accord.Status.PROPOSED;
            military.keep(accord);
        }
        assertEquals(Military.MAX_ACCORDS, military.accords.size());
        assertTrue(military.accords.containsKey("a11"), "open accords are kept");
    }

    @Test void militaryOrdersParsePlatoonsObjectivesFormationsAndAccords() {
        var parsed = orders("{\"squads\":{\"north\":{\"members\":[\"" + A + "\",\"" + B + "\"],\"leader\":\"" + A + "\","
            + "\"objective\":{\"text\":\"raid the mill\",\"place\":\"mill\",\"king\":\"king_b\"},\"formation\":{\"shape\":\"wedge\"}}},"
            + "\"platoons\":{\"first\":{\"squads\":[\"north\"],\"officer\":\"" + C + "\"}},"
            + "\"war\":{\"declare\":[\"king_b\"],\"aims\":{\"king_b\":\"the river ford\"},\"surrender\":[\"king_c\"]},"
            + "\"accords\":{\"propose\":[{\"id\":\"truce\",\"with\":\"king_c\",\"terms\":\"stop\",\"peace\":true,"
            + "\"cede\":{\"by\":\"proposer\",\"x\":5,\"z\":5,\"radius\":4},\"merge\":\"partner\"}],\"accept\":[\"king_d:deal\"]},"
            + "\"prisoners\":{\"release\":[\"" + D + "\"]}}");
        Squad north = parsed.squads().get("north");
        assertEquals(new Squad.Objective("raid the mill", "mill", "king_b"), north.objective());
        assertEquals(new Formation("wedge", Formation.DEFAULT_SPACING), north.formation());
        assertEquals(new Platoon(List.of("north"), C), parsed.platoons().get("first"));
        assertEquals("the river ford", parsed.aims().get("king_b"));
        assertEquals(List.of("king_c"), parsed.surrender());
        Accord proposal = parsed.accords().propose().getFirst();
        assertTrue(proposal.peace);
        assertEquals(new Accord.Cession("proposer", 5, 5, 4), proposal.cede);
        assertEquals("partner", proposal.merge);
        assertEquals(List.of("king_d:deal"), parsed.accords().accept());
        assertEquals(List.of(D), parsed.release());

        for (String bad : List.of(
            "{\"platoons\":{\"p\":{\"squads\":[],\"officer\":\"" + C + "\"}}}",
            "{\"squads\":{\"s\":{\"members\":[\"" + A + "\"]}},\"platoons\":{\"p\":{\"squads\":[\"t\"],\"officer\":\"" + C + "\"}}}",
            "{\"squads\":{\"s\":{\"members\":[\"" + A + "\"],\"formation\":{\"shape\":\"blob\"}}}}",
            "{\"squads\":{\"s\":{\"members\":[\"" + A + "\"],\"formation\":{\"shape\":\"line\",\"spacing\":9}}}}",
            "{\"war\":{\"declare\":[\"k\"],\"surrender\":[\"k\"]}}",
            "{\"accords\":{\"propose\":[{\"id\":\"x\",\"with\":\"k\",\"terms\":\" \"}]}}",
            "{\"accords\":{\"propose\":[{\"id\":\"x\",\"with\":\"k\",\"terms\":\"t\",\"cede\":{\"by\":\"proposer\",\"x\":0,\"z\":0,\"radius\":99}}]}}",
            "{\"accords\":{\"accept\":[\"k:x\"],\"reject\":[\"k:x\"]}}",
            "{\"prisoners\":{\"release\":[\"KING\"]}}"))
            assertThrows(IllegalArgumentException.class, () -> orders(bad), bad);
    }

    @Test void handlerRejectsOrdersItCannotHonourWithoutMutating() {
        KingdomState kingdom = kingdom(KING, A, B);
        var config = ModConfiguration.defaults();
        var context = new DecisionContext(null, config, config.kings().getFirst(), kingdom, Map.of(), (id, category, summary) -> {});
        var handler = new MilitaryHandler();
        for (String bad : List.of(
            "{\"war\":{\"aims\":{\"king_b\":\"gold\"}}}",
            "{\"war\":{\"surrender\":[\"king_b\"]}}",
            "{\"prisoners\":{\"release\":[\"" + C + "\"]}}",
            "{\"squads\":{\"s\":{\"members\":[\"" + A + "\"]}},\"platoons\":{\"p\":{\"squads\":[\"s\"],\"officer\":\"" + C + "\"}}}",
            "{\"accords\":{\"accept\":[\"king_b:deal\"]}}"))
            assertThrows(IllegalArgumentException.class, () -> handler.prepare(context, JsonParser.parseString(bad)), bad);
        Runnable apply = handler.prepare(context, JsonParser.parseString("{\"squads\":{\"s\":{\"members\":[\"" + A + "\",\"" + B + "\"],"
            + "\"leader\":\"" + A + "\",\"formation\":{\"shape\":\"line\"},\"objective\":{\"text\":\"hold\"}}},"
            + "\"platoons\":{\"p\":{\"squads\":[\"s\"],\"officer\":\"" + KING + "\"}}}"));
        assertNull(kingdom.military, "prepare does not mutate");
        apply.run();
        assertEquals("line", kingdom.military.squads.get("s").formation().shape(), "enlisting keeps formation");
        assertEquals("hold", kingdom.military.squads.get("s").objective().text(), "enlisting keeps objective");
        assertEquals("p", kingdom.military.platoonOf("s"));
    }

    @Test void endingHostilityClearsDeclarationAimsAndStance() {
        KingdomState kingdom = kingdom(KING);
        kingdom.military().wars.put("king_b", 3L);
        kingdom.military().warAims.put("king_b", "ford");
        kingdom.government.setRelationship("king:king_b", FriendlyFire.HOSTILE);
        assertTrue(MilitaryHandler.endHostility(kingdom, "king_b"));
        assertTrue(kingdom.military.wars.isEmpty());
        assertTrue(kingdom.military.warAims.isEmpty());
        assertEquals("neutral", kingdom.government.relationships.get("king:king_b"));
        assertFalse(MilitaryHandler.endHostility(kingdom, "king_b"), "nothing left to end");
    }

    @Test void electionContestAndDynastyRankCitizens() {
        KingdomState kingdom = kingdom(KING, A, B, C, D);
        Department guild = new Department();
        guild.members = List.of(A, B, D);
        guild.officers = List.of(C);
        kingdom.management().departments.put("guild", guild);
        assertTrue(Succession.kingDied(kingdom, KING, true));
        assertEquals(C, chosen(SuccessionMode.ELECTION, kingdom), "every member votes for its officer");

        KingdomState contest = kingdom(KING, A, B, C);
        contest.workers.get(1).experience = Map.of("farm", 3, "mine", 4);
        contest.workers.get(2).experience = Map.of("farm", 5);
        assertTrue(Succession.kingDied(contest, KING, true));
        assertEquals(B, chosen(SuccessionMode.CONTEST, contest), "most successful work");
        assertEquals(A, chosen(SuccessionMode.CONTEST, kingdom(null, A, B)), "no record: longest serving");

        KingdomState dynasty = kingdom(KING, A, B, C);
        dynasty.succession().family = List.of(D, C, B);
        dynasty.succession().heir = A;
        assertTrue(Succession.kingDied(dynasty, KING, true));
        assertEquals(C, chosen(SuccessionMode.DYNASTY, dynasty), "first living family member");
        var unloaded = SuccessionLine.of(SuccessionMode.DYNASTY, "k", dynasty).choose(uuid -> !uuid.equals(C), 0, 1200);
        assertEquals(SuccessionLine.Outcome.WAIT, unloaded.outcome(), "waits for the royal heir");
        assertEquals(A, chosen(SuccessionMode.DYNASTY, kingdom(null, A, B)), "no family: first available");
    }

    @Test void settingsDefaultOffAndValidateNewFields() {
        SuccessionSettings defaults = SuccessionSettings.defaults();
        assertFalse(defaults.allowSecession());
        assertFalse(defaults.allowMergers());
        assertFalse(defaults.refoundCollapsed());
        assertFalse(defaults.claimants());
        assertNull(defaults.successorModel(2), "no list keeps the previous model");
        var listed = new Gson().fromJson("{\"successorModels\":[\"m1\",\"m2\"],\"instability\":\"civil_war\"}", SuccessionSettings.class);
        listed.validate();
        assertEquals("m1", listed.successorModel(2));
        assertEquals("m2", listed.successorModel(3));
        assertEquals("m1", listed.successorModel(4));
        assertTrue(listed.civilWar() && listed.claimants());
        assertThrows(IllegalArgumentException.class, () -> new Gson().fromJson("{\"instability\":\"chaos\"}", SuccessionSettings.class).validate());
        assertThrows(IllegalArgumentException.class, () -> new Gson().fromJson("{\"reservedSlots\":[\"bad id!\"]}", SuccessionSettings.class).validate());
        WarfareSettings warfare = WarfareSettings.defaults();
        assertFalse(warfare.friendlyFire() || warfare.allowWarDestruction() || warfare.allowWarPlunder());
        assertTrue(FriendlyFire.isFriendly(true, null));
        assertTrue(FriendlyFire.isFriendly(false, FriendlyFire.ALLIED));
        assertFalse(FriendlyFire.isFriendly(false, FriendlyFire.HOSTILE));
    }

    @Test void successionFieldAcceptsFamilyAndIndependence() {
        var orders = SuccessionField.parse(JsonParser.parseString("{\"family\":[\"" + A + "\"],\"independence\":{\"slot\":\"king_9\","
            + "\"ruler\":\"" + B + "\",\"citizens\":[\"" + C + "\"],\"radius\":12}}"));
        assertFalse(orders.heirGiven());
        assertEquals(List.of(A), orders.family());
        assertEquals(new SuccessionField.Independence("king_9", B, List.of(C), 12), orders.independence());
        for (String bad : List.of("{}", "{\"family\":[\"x\"]}", "{\"independence\":{\"slot\":\"k\",\"ruler\":\"" + B + "\",\"radius\":4}}",
                "{\"independence\":{\"slot\":\"k\",\"ruler\":\"" + B + "\",\"citizens\":[\"" + B + "\"],\"radius\":12}}"))
            assertThrows(IllegalArgumentException.class, () -> new SuccessionField().validate(JsonParser.parseString(bad)), bad);
    }

    @Test void secessionMovesCitizensWithoutDuplicatesAndCrownsTheRuler() {
        KingdomState parent = kingdom(KING, A, B, C, D);
        parent.workers.get(1).template = "farm";
        parent.templates.put("farm", BehaviorMachine.parse("{\"id\":\"farm\",\"initialState\":\"s\",\"states\":{\"s\":{\"action\":\"observe\",\"onSuccess\":\"STOP\",\"onFailure\":\"STOP\"}}}"));
        parent.military().squads.put("s", new Squad(List.of(A, B, C), B, null));
        parent.succession().heir = B;
        parent.workers.get(2).captor = "someone";
        KingdomState child = Realignment.secede(parent, B, List.of(C), "independence");
        assertNoDuplicates(parent, child);
        assertEquals(B, child.kingUuid);
        assertEquals(1, child.generation);
        assertEquals(List.of(C), child.workers.stream().map(worker -> worker.uuid).toList());
        assertTrue(child.templates.containsKey("farm"), "templates the leavers run go with them");
        assertNull(child.kingBehavior.captor);
        assertEquals("independence", child.succession.lastMode);
        assertEquals(List.of(A), parent.military.squads.get("s").members());
        assertNull(parent.military.squads.get("s").leader());
        assertNull(parent.succession.heir);
        assertEquals(KING, parent.kingUuid, "the parent's King is untouched");
        assertThrows(IllegalArgumentException.class, () -> Realignment.secede(parent, B, List.of(), "again"), "B already left");
    }

    @Test void mergerRetiresTheKingAndEndsTheAbsorbedKingdom() {
        KingdomState absorber = kingdom(KING, A);
        KingdomState absorbed = kingdom(B, C);
        absorbed.claimEstablished = true;
        absorbed.centerX = 50;
        absorbed.government.radius = 16;
        absorbed.workers.getFirst().template = "farm";
        String farm = "{\"id\":\"farm\",\"initialState\":\"s\",\"states\":{\"s\":{\"action\":\"observe\",\"onSuccess\":\"STOP\",\"onFailure\":\"STOP\"}}}";
        absorbed.templates.put("farm", BehaviorMachine.parse(farm));
        absorber.templates.put("farm", BehaviorMachine.parse(farm));
        absorber.military().wars.put("king_b", 1L);
        Realignment.merge(absorber, "king_a", absorbed, "king_b");
        assertNoDuplicates(absorber, absorbed);
        assertEquals(List.of(A, C, B), absorber.workers.stream().map(worker -> worker.uuid).toList(), "the old King is a citizen");
        assertEquals("king_b_farm", absorber.workers.get(1).template, "colliding templates are renamed");
        assertTrue(absorber.templates.containsKey("king_b_farm"));
        assertTrue(Territory.contains(absorber.military, false, "minecraft:overworld", 60, 10), "the absorbed claim is annexed");
        assertTrue(absorber.military.wars.isEmpty());
        assertTrue(absorbed.collapsed);
        assertNull(absorbed.kingUuid);
        assertTrue(absorbed.workers.isEmpty());
        assertFalse(Realignment.refound(absorbed), "nobody is left to re-found it");
        assertThrows(IllegalStateException.class, () -> Realignment.merge(absorber, "king_a", absorbed, "king_b"));
    }

    @Test void refoundingStartsAnInterregnumWithAFreshRealm() {
        KingdomState fallen = kingdom(KING, A, B);
        fallen.memory = "old";
        fallen.government.name = "Old";
        fallen.military().wars.put("king_b", 1L);
        assertFalse(Realignment.refound(fallen), "a standing kingdom is not re-founded");
        assertTrue(Succession.kingDied(fallen, KING, false));
        assertTrue(Realignment.refound(fallen));
        assertFalse(fallen.collapsed);
        assertTrue(fallen.successionPending);
        assertEquals("", fallen.memory);
        assertNull(fallen.military);
        assertFalse(fallen.claimEstablished, "the new King claims where it stands");
        Succession.promote(fallen, A, SuccessionMode.FIRST_AVAILABLE, SuccessionSettings.defaults(), true);
        assertEquals(A, fallen.kingUuid);
        assertNoDuplicates(fallen);
    }

    @Test void claimantsAreOfficersAndCommandTheirFollowers() {
        KingdomState kingdom = kingdom(KING, A, B, C, D);
        kingdom.workers.get(3).title = "Captain";
        Department guild = new Department();
        guild.members = List.of(B);
        guild.officers = List.of(A);
        kingdom.management().departments.put("guild", guild);
        kingdom.military().squads.put("s", new Squad(List.of(D, C), D, null));
        assertEquals(List.of(A, D), Claimants.of(kingdom));
        assertEquals(Set.of(B), Claimants.followers(kingdom, A));
        assertEquals(Set.of(C), Claimants.followers(kingdom, D));
    }

    @Test void reservedSlotsMustBeListedDisabledAndEmpty() {
        var base = ModConfiguration.defaults();
        var config = base.addKing("king_9");
        var settings = new Gson().fromJson("{\"reservedSlots\":[\"king_9\",\"king_1\"]}", SuccessionSettings.class);
        Map<String, KingdomState> kingdoms = new HashMap<>();
        kingdoms.put("king_9", new KingdomState());
        assertTrue(ReservedSlots.vacant(settings, config, kingdoms, "king_9"));
        assertTrue(ReservedSlots.vacant(settings, config, kingdoms, "king_1"), "king_1 is disabled by default and empty");
        assertFalse(ReservedSlots.vacant(SuccessionSettings.defaults(), config, kingdoms, "king_9"), "not listed");
        kingdoms.get("king_9").workers.add(new CitizenState());
        assertFalse(ReservedSlots.vacant(settings, config, kingdoms, "king_9"), "holds citizens");
        assertFalse(ReservedSlots.vacant(settings, config.editKing("king_1", "enabled", "true"), kingdoms, "king_1"), "enabled");
    }

    @Test void newPrimitivesAreInTheCatalog() {
        for (String name : List.of("hold_formation", "escort", "scout", "request_reinforcement", "answer_alert", "equip_offhand",
                "drink", "throw_potion", "hand_over", "raze", "plunder", "besiege", "capture"))
            assertTrue(PrimitiveCatalog.contains(name), name);
    }

    @Test void warRecordsSurviveASaveAndOldSavesLoadEmpty(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        Files.writeString(file, "{\"formatVersion\":2,\"kingdoms\":{\"king_1\":{\"military\":{\"squads\":{\"s\":{\"members\":[\"" + A + "\"]}}}}}}");
        Military old = WorldStateStore.load(file, 0).kingdoms().get("king_1").military;
        assertTrue(old.platoons.isEmpty() && old.sieges.isEmpty() && old.accords.isEmpty() && old.annexed.isEmpty());
        assertNull(old.squads.get("s").formation());

        var state = new KingdomState();
        Military military = state.military();
        military.sieges.put("king_b", Siege.begin(5));
        military.sieges.get("king_b").hold(A, 6);
        military.prisoners.put(B, new Prisoner("king_b", A, 2));
        Accord accord = new Accord();
        accord.id = "truce";
        accord.proposer = "king_1";
        accord.partner = "king_b";
        accord.terms = "t";
        accord.cede = new Accord.Cession("partner", 1, 2, 4);
        military.keep(accord);
        military.annexed.add(new Area(1, 2, 4, "minecraft:overworld", "king_b"));
        state.succession().family = new ArrayList<>(List.of(A));
        Map<String, KingdomState> kingdoms = new HashMap<>();
        kingdoms.put("king_1", state);
        WorldStateStore.save(file, kingdoms, 1_000);
        KingdomState loaded = WorldStateStore.load(file, 2_000).kingdoms().get("king_1");
        assertEquals(6L, loaded.military.sieges.get("king_b").besiegers.get(A));
        assertEquals(military.prisoners, loaded.military.prisoners);
        assertEquals(accord.toString(), loaded.military.accords.get("truce").toString());
        assertEquals(military.annexed, loaded.military.annexed);
        assertEquals(List.of(A), loaded.succession.family);
    }
}
