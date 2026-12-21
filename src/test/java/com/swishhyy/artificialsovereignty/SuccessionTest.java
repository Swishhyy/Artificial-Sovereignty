package com.swishhyy.artificialsovereignty;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.config.SettingsFile;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionHandler;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.succession.Succession;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionField;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionLine;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionLine.Outcome;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionMode;
import com.swishhyy.artificialsovereignty.world.succession.SuccessionSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

class SuccessionTest {
    private static final String KING = "00000000-0000-0000-0000-000000000099";
    private static final String A = "00000000-0000-0000-0000-00000000000a";
    private static final String B = "00000000-0000-0000-0000-00000000000b";
    private static final String C = "00000000-0000-0000-0000-00000000000c";
    private static final Predicate<String> ALL_LOADED = uuid -> true;
    private static final long MAX_WAIT = 1200;

    private static KingdomState kingdom(String... workers) {
        KingdomState kingdom = new KingdomState();
        kingdom.kingUuid = KING;
        for (String uuid : workers) {
            CitizenState citizen = new CitizenState();
            citizen.uuid = uuid;
            kingdom.workers.add(citizen);
        }
        return kingdom;
    }

    private static KingdomState interregnum(String... workers) {
        KingdomState kingdom = kingdom(workers);
        assertTrue(Succession.kingDied(kingdom, KING, true));
        return kingdom;
    }

    private static String chosen(SuccessionMode mode, KingdomState kingdom) {
        var choice = SuccessionLine.of(mode, "smoke", kingdom).choose(ALL_LOADED, 0, MAX_WAIT);
        assertEquals(Outcome.PROMOTE, choice.outcome());
        return choice.heir();
    }

    @Test void firstAvailableTakesFirstLoadedCitizenWithoutWaiting() {
        KingdomState kingdom = interregnum(A, B, C);
        assertEquals(A, chosen(SuccessionMode.FIRST_AVAILABLE, kingdom));
        var choice = SuccessionLine.of(SuccessionMode.FIRST_AVAILABLE, "smoke", kingdom).choose(Set.of(B, C)::contains, 0, MAX_WAIT);
        assertEquals(B, choice.heir());
        assertFalse(choice.fallback());
    }

    @Test void designatedHeirIsPreferredAndIgnoredOnceGone() {
        KingdomState kingdom = interregnum(A, B, C);
        kingdom.succession().heir = C;
        assertEquals(C, chosen(SuccessionMode.DESIGNATED_HEIR, kingdom));
        kingdom.workers.removeIf(worker -> worker.uuid.equals(C));
        assertEquals(A, chosen(SuccessionMode.DESIGNATED_HEIR, kingdom));
        kingdom.succession().heir = null;
        assertEquals(A, chosen(SuccessionMode.DESIGNATED_HEIR, kingdom));
    }

    @Test void officerModePrefersDepartmentOfficersThenTitledCitizens() {
        KingdomState kingdom = interregnum(A, B, C);
        assertEquals(A, chosen(SuccessionMode.OFFICER, kingdom), "no officers: first citizen");
        kingdom.workers.get(1).title = " ";
        assertEquals(A, chosen(SuccessionMode.OFFICER, kingdom), "a blank title is no title");
        kingdom.workers.get(2).title = "Steward";
        assertEquals(C, chosen(SuccessionMode.OFFICER, kingdom));
        kingdom.management = new Management();
        Department department = new Department();
        department.members = List.of(B, C);
        department.officers = List.of(B);
        kingdom.management.departments.put("farms", department);
        assertEquals(B, chosen(SuccessionMode.OFFICER, kingdom));
    }

    @Test void longestServingWaitsForTheEarliestRecruit() {
        KingdomState kingdom = interregnum(A, B);
        var line = SuccessionLine.of(SuccessionMode.LONGEST_SERVING, "smoke", kingdom);
        assertEquals(A, line.choose(ALL_LOADED, 0, MAX_WAIT).heir());
        assertEquals(Outcome.WAIT, line.choose(Set.of(B)::contains, 0, MAX_WAIT).outcome());
    }

    @Test void randomIsDeterministicPerKingdomAndGeneration() {
        KingdomState first = interregnum(A, B, C);
        KingdomState reordered = interregnum(C, A, B);
        assertEquals(SuccessionLine.of(SuccessionMode.RANDOM, "smoke", first).order(),
            SuccessionLine.of(SuccessionMode.RANDOM, "smoke", reordered).order(), "order of recruitment does not matter");
        var seen = new java.util.HashSet<String>();
        for (int generation = 1; generation <= 20; generation++) {
            first.generation = generation;
            seen.add(chosen(SuccessionMode.RANDOM, first));
        }
        assertTrue(seen.size() > 1, "different generations draw different heirs");
        assertTrue(Set.of(A, B, C).containsAll(seen));
    }

    @Test void unloadedPreferredHeirIsAwaitedThenSkipped() {
        KingdomState kingdom = interregnum(A, B);
        kingdom.succession().heir = B;
        var line = SuccessionLine.of(SuccessionMode.DESIGNATED_HEIR, "smoke", kingdom);
        Predicate<String> onlyA = A::equals;
        assertEquals(Outcome.WAIT, line.choose(onlyA, 0, MAX_WAIT).outcome());
        assertEquals(Outcome.WAIT, line.choose(onlyA, MAX_WAIT - 20, MAX_WAIT).outcome());
        var fallback = line.choose(onlyA, MAX_WAIT, MAX_WAIT);
        assertEquals(A, fallback.heir());
        assertTrue(fallback.fallback());
        var heirLoaded = line.choose(B::equals, MAX_WAIT, MAX_WAIT);
        assertEquals(B, heirLoaded.heir());
        assertFalse(heirLoaded.fallback());
    }

    @Test void timeWithNobodyLoadedDoesNotSkipThePreferredHeir() {
        KingdomState kingdom = interregnum(A, B);
        kingdom.succession().heir = B;
        var line = SuccessionLine.of(SuccessionMode.DESIGNATED_HEIR, "smoke", kingdom);
        long waited = 0;
        for (int pass = 0; pass < 1000; pass++)
            if (line.choose(uuid -> false, waited, MAX_WAIT).outcome() == Outcome.WAIT) waited += 20;
        assertEquals(0, waited, "a server with every citizen unloaded does not run the fallback clock");
        assertEquals(B, line.choose(ALL_LOADED, waited, MAX_WAIT).heir());
    }

    @Test void neverPromotesUnloadedAndCollapsesOnlyWhenNobodyIsLeft() {
        KingdomState kingdom = interregnum(A, B);
        for (SuccessionMode mode : SuccessionMode.values())
            assertEquals(Outcome.HOLD, SuccessionLine.of(mode, "smoke", kingdom).choose(uuid -> false, 10 * MAX_WAIT, MAX_WAIT).outcome(), mode.id());
        kingdom.workers.clear();
        assertEquals(Outcome.COLLAPSE, SuccessionLine.of(SuccessionMode.FIRST_AVAILABLE, "smoke", kingdom).choose(ALL_LOADED, 0, MAX_WAIT).outcome());
    }

    @Test void promotionKeepsCitizenStateAndRefreshesTheReign() {
        KingdomState kingdom = kingdom(A, B);
        kingdom.objective = "old";
        kingdom.memory = "old";
        kingdom.knowledgeNotes = "facts";
        kingdom.government.name = "Old Realm";
        kingdom.workers.getFirst().bed = "1,64,1";
        kingdom.succession().heir = B;
        Succession.kingDied(kingdom, KING, true);
        CitizenState king = Succession.promote(kingdom, A, SuccessionMode.FIRST_AVAILABLE, SuccessionSettings.defaults(), true);
        assertEquals(A, kingdom.kingUuid);
        assertSame(king, kingdom.kingBehavior);
        assertEquals("1,64,1", king.bed);
        assertEquals(2, kingdom.generation);
        assertEquals(List.of(B), kingdom.workers.stream().map(worker -> worker.uuid).toList());
        assertEquals("", kingdom.objective);
        assertEquals("", kingdom.memory);
        assertEquals("", kingdom.knowledgeNotes);
        assertEquals(new Government().name, kingdom.government.name);
        assertFalse(kingdom.successionPending);
        assertNull(kingdom.succession().heir);
        assertEquals("first_available", kingdom.succession().lastMode);
    }

    @Test void inheritanceSettingsKeepFactsGovernmentAndTemplates() {
        KingdomState kingdom = kingdom(A, B);
        kingdom.knowledgeNotes = "facts";
        kingdom.memory = "iron lies east";
        kingdom.government.name = "Old Realm";
        kingdom.templates.put("farm", null);
        kingdom.workers.get(1).template = "farm";
        Succession.kingDied(kingdom, KING, true);
        var keep = new SuccessionSettings("first_available", "inherit_facts", true, true, 0);
        Succession.promote(kingdom, A, SuccessionMode.FIRST_AVAILABLE, keep, true);
        assertEquals("facts", kingdom.knowledgeNotes);
        assertTrue(kingdom.memory.startsWith("Predecessor's notes") && kingdom.memory.endsWith("iron lies east"));
        assertEquals("Old Realm", kingdom.government.name);
        assertEquals("farm", kingdom.workers.getFirst().template);

        Succession.kingDied(kingdom, A, true);
        var discard = new SuccessionSettings("first_available", "reset", false, false, 0);
        CitizenState farmer = citizen(C);
        farmer.template = "farm";
        kingdom.workers.add(farmer);
        Succession.promote(kingdom, B, SuccessionMode.FIRST_AVAILABLE, discard, true);
        assertTrue(kingdom.templates.isEmpty());
        assertNull(kingdom.workers.getFirst().template);
    }

    @Test void promotedOfficerLeavesItsDepartment() {
        KingdomState kingdom = kingdom(A, B);
        kingdom.management = new Management();
        Department department = new Department();
        department.members = List.of(A, B);
        department.officers = List.of(A);
        kingdom.management.departments.put("farms", department);
        Succession.kingDied(kingdom, KING, true);
        Succession.promote(kingdom, A, SuccessionMode.OFFICER, SuccessionSettings.defaults(), true);
        assertEquals(List.of(B), department.members);
        assertEquals(List.of(), department.officers);
    }

    @Test void guardsAgainstASecondKing() {
        KingdomState kingdom = kingdom(A, B);
        assertFalse(Succession.kingDied(kingdom, A, true), "a citizen's death is not the King's");
        assertTrue(Succession.kingDied(kingdom, KING, true));
        assertFalse(Succession.kingDied(kingdom, KING, true), "a repeated death event is ignored");
        Succession.promote(kingdom, A, SuccessionMode.FIRST_AVAILABLE, SuccessionSettings.defaults(), true);
        assertThrows(IllegalStateException.class,
            () -> Succession.promote(kingdom, B, SuccessionMode.FIRST_AVAILABLE, SuccessionSettings.defaults(), true));
        assertFalse(Succession.kingDied(kingdom, KING, true), "the old King's late death event does not end the new reign");
        assertEquals(A, kingdom.kingUuid);
        assertEquals(2, kingdom.generation);

        Succession.kingDied(kingdom, A, true);
        assertThrows(IllegalStateException.class,
            () -> Succession.promote(kingdom, C, SuccessionMode.FIRST_AVAILABLE, SuccessionSettings.defaults(), true), "only citizens");
    }

    @Test void collapsePolicyEndsTheKingdom() {
        KingdomState kingdom = kingdom(A);
        kingdom.workers.getFirst().template = "farm";
        assertTrue(Succession.kingDied(kingdom, KING, false));
        assertTrue(kingdom.collapsed);
        assertFalse(kingdom.successionPending);
        assertNull(kingdom.workers.getFirst().template);
        assertThrows(IllegalStateException.class,
            () -> Succession.promote(kingdom, A, SuccessionMode.FIRST_AVAILABLE, SuccessionSettings.defaults(), true));
    }

    @Test void settingsDefaultMissingFieldsAndRejectBadValues(@TempDir Path directory) throws Exception {
        SuccessionSettings defaults = SuccessionSettings.load(directory);
        assertEquals(SuccessionMode.FIRST_AVAILABLE, defaults.successionMode());
        assertTrue(Files.exists(directory.resolve(SuccessionSettings.FILE_NAME)));
        var partial = new Gson().fromJson("{\"mode\":\"officer\"}", SuccessionSettings.class);
        assertTrue(partial.inheritTemplates());
        assertFalse(partial.inheritGovernment());
        assertFalse(partial.inheritFacts());
        assertThrows(IllegalArgumentException.class, () -> new SuccessionSettings("coup", null, null, null, 0).validate());
        assertThrows(IllegalArgumentException.class, () -> new SuccessionSettings(null, "everything", null, null, 0).validate());
        assertThrows(IllegalArgumentException.class, () -> new SuccessionSettings(null, null, null, null, 5).validate());
        Files.writeString(directory.resolve(SuccessionSettings.FILE_NAME), "{\"mode\":\"bogus\"}");
        assertThrows(IllegalStateException.class, () -> SuccessionSettings.load(directory));
        SettingsFile.save(directory, SuccessionSettings.FILE_NAME, new SuccessionSettings("random", "inherit_facts", true, false, 600));
        assertEquals(600, SuccessionSettings.load(directory).maxPendingTicks());
    }

    @Test void decisionFieldAcceptsOnlyAHeirOrNull() {
        SuccessionField field = new SuccessionField();
        assertEquals(A, SuccessionField.parse(JsonParser.parseString("{\"heir\":\"" + A + "\"}")).heir());
        assertTrue(SuccessionField.parse(JsonParser.parseString("{\"heir\":null}")).heirGiven());
        for (String bad : List.of("{}", "[]", "{\"heir\":5}", "{\"heir\":\"king\"}", "{\"heir\":\"" + A.toUpperCase() + "\"}",
                "{\"heir\":\"" + A + "\",\"extra\":1}"))
            assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString(bad)), bad);
    }

    @Test void heirMustBeOneOfTheKingdomsCitizens() {
        KingdomState kingdom = kingdom(A);
        var config = ModConfiguration.defaults();
        var context = new DecisionContext(null, config, config.kings().getFirst(), kingdom, Map.of(), (id, category, summary) -> {});
        var handler = new SuccessionHandler();
        for (String outsider : List.of(B, KING))
            assertThrows(IllegalArgumentException.class,
                () -> handler.prepare(context, JsonParser.parseString("{\"heir\":\"" + outsider + "\"}")), outsider);
        Runnable apply = handler.prepare(context, JsonParser.parseString("{\"heir\":\"" + A + "\"}"));
        assertNull(kingdom.succession, "prepare does not mutate");
        apply.run();
        assertEquals(A, kingdom.succession.heir);
        handler.prepare(context, JsonParser.parseString("{\"heir\":null}")).run();
        assertNull(kingdom.succession.heir);
    }

    private static CitizenState citizen(String uuid) {
        CitizenState citizen = new CitizenState();
        citizen.uuid = uuid;
        return citizen;
    }

    @org.junit.jupiter.api.Test void aKingLostBeforeFoundingIsReplacedAFewTimes() {
        KingdomState kingdom = new KingdomState();
        for (int attempt = 1; attempt <= Succession.MAX_FAILED_STARTS; attempt++) {
            kingdom.kingUuid = "king-" + attempt;
            org.junit.jupiter.api.Assertions.assertTrue(Succession.kingDied(kingdom, kingdom.kingUuid, true));
            org.junit.jupiter.api.Assertions.assertTrue(Succession.restartFailedStart(kingdom));
            org.junit.jupiter.api.Assertions.assertFalse(kingdom.collapsed || kingdom.successionPending);
            org.junit.jupiter.api.Assertions.assertEquals(attempt + 1, kingdom.generation);
        }
        kingdom.kingUuid = "last";
        Succession.kingDied(kingdom, "last", true);
        org.junit.jupiter.api.Assertions.assertFalse(Succession.restartFailedStart(kingdom), "limit reached");

        KingdomState founded = new KingdomState();
        founded.kingUuid = "k";
        founded.claimEstablished = true;
        Succession.kingDied(founded, "k", true);
        org.junit.jupiter.api.Assertions.assertFalse(Succession.restartFailedStart(founded), "a founded realm goes to succession");
    }
}
