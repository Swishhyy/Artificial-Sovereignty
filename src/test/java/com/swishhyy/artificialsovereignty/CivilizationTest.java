package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.GovernmentPlan;
import com.swishhyy.artificialsovereignty.governance.Correspondence;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.llm.RequestBudget;
import com.swishhyy.artificialsovereignty.economy.SurvivalRecipes;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CivilizationTest {
    @Test void rejectsUnknownDecisionAndInvalidTypes() {
        assertFalse(KingDecision.parse("{\"command\":\"op player\"}").has("command"), "an unknown field never reaches execution");
        assertThrows(RuntimeException.class, () -> KingDecision.parse("{\"assignAll\":\"true\"}"));
        assertEquals(1, KingDecision.parse("{\"recruit\":999}").get("recruit").getAsInt(), "one recruit per decision");
        assertThrows(RuntimeException.class, () -> KingDecision.parse("{\"recruit\":-1}"));
        assertThrows(RuntimeException.class, () -> KingDecision.parse("{\"government\":{\"relationships\":{\"player:test\":\"invalid\"}}}"));
        assertDoesNotThrow(() -> KingDecision.parse("{\"recruit\":1,\"government\":{\"relationships\":{\"player:test\":\"hostile\"}}}"));
    }

    @Test void blueprintsAreRelativeAndBounded() {
        var block = new Blueprint.Placement(0, 0, 0, "oak_planks");
        assertDoesNotThrow(() -> Blueprint.validate(new Blueprint("house", List.of(block))));
        assertThrows(IllegalArgumentException.class, () -> Blueprint.validate(new Blueprint("duplicate", List.of(block, block))));
        assertThrows(IllegalArgumentException.class, () -> Blueprint.validate(new Blueprint("too_far", List.of(new Blueprint.Placement(100, 0, 0, "stone")))));
    }

    @Test void governanceCanChangeAndRemoveLawsWithoutOpPermissions() {
        var government = new Government();
        government.setLaw("entry", "Visitors must ask before entering");
        assertTrue(government.laws.containsKey("entry"));
        government.setEnforcement("entry", new Government.Enforcement("entry", "warn", true));
        assertEquals("warn", government.enforcement.get("entry").response());
        government.setLaw("entry", "");
        assertFalse(government.laws.containsKey("entry"));
        assertFalse(government.enforcement.containsKey("entry"));
        government.setRelationship("player:Alex", "hostile");
        assertTrue(government.hostileTo("player:Alex"));
        government.setRelationship("player:Alex", "peaceful");
        assertFalse(government.hostileTo("player:Alex"));
        assertTrue(Government.contains(100, 100, 110, 110, 16));
        assertFalse(Government.contains(100, 100, 117, 110, 16));
    }

    @Test void knowledgeReturnsFactsWithoutPrescribedRoles() {
        assertFalse(com.swishhyy.artificialsovereignty.knowledge.KnowledgeCatalog.search("wheat").isEmpty());
        assertTrue(com.swishhyy.artificialsovereignty.knowledge.KnowledgeCatalog.search("nonsense_xyz").isEmpty());
        assertDoesNotThrow(() -> KingDecision.parse("{\"knowledge\":[\"farming\"]}"));
    }

    @Test void sharedBudgetLimitsRateAndConcurrency() {
        var budget = new RequestBudget();
        assertTrue(budget.acquire(1000, 3, 2));
        assertTrue(budget.acquire(1001, 3, 2));
        assertFalse(budget.acquire(1002, 3, 2));
        budget.release();
        assertTrue(budget.acquire(1003, 3, 2));
        budget.release(); budget.release();
        assertFalse(budget.acquire(2000, 3, 2));
        assertTrue(budget.acquire(61000, 3, 2));
    }

    @Test void resumesStateAndKeepsConfigSecretsOutOfEditableFields() {
        var config = ModConfiguration.defaults();
        var next = config.editKing("king_1", "enabled", "true");
        assertTrue(next.kings().getFirst().enabled());
        assertFalse(config.kings().getFirst().enabled());
        assertThrows(IllegalArgumentException.class, () -> config.editKing("king_1", "cliCommand", "anything"));
        var machine = BehaviorMachine.parse("""
            {"id":"resume","initialState":"a","states":{
              "a":{"action":"wait","onSuccess":"b"},
              "b":{"action":"observe","onSuccess":"STOP"}}}
            """);
        var interpreter = new BehaviorInterpreter(machine, "b");
        assertEquals("b", interpreter.currentState());
        interpreter.tick((a,b) -> BehaviorInterpreter.Outcome.SUCCESS, 1);
        assertTrue(interpreter.finished());
        assertEquals(3, SurvivalRecipes.RECIPES.get("bread").inputs().get("wheat"));
    }
    @Test void visitConditionsAreIndependentAndDoNotFlood() {
        var first = new com.swishhyy.artificialsovereignty.governance.Visit();
        var second = new com.swishhyy.artificialsovereignty.governance.Visit();
        assertTrue(first.started("armed", true, 0));
        assertFalse(first.started("armed", true, 150));
        assertFalse(first.started("armed", false, 160));
        assertTrue(first.started("armed", true, 180));
        assertTrue(first.allow("block_break", 180));
        assertFalse(first.allow("block_break", 190));
        assertTrue(second.allow("block_break", 190));
        assertTrue(first.allow("block_break", 280));
    }

    @Test void workReportsKeepSeparateRevisionTotals() {
        var report = new com.swishhyy.artificialsovereignty.behavior.WorkReport();
        report.record("walk", BehaviorInterpreter.Outcome.RUNNING);
        report.record("walk", BehaviorInterpreter.Outcome.SUCCESS);
        report.record("cut", BehaviorInterpreter.Outcome.FAILURE);
        assertEquals("v1 success=1 failure=1 most failed=cut=1", report.summary());
        report.revise();
        assertEquals("v2 success=0 failure=0 prior v1 success=1 failure=1", report.summary());
    }

    @Test void diplomaticMessagesAreAcknowledgedByPosition() {
        var inbox = new java.util.ArrayList<String>();
        for (int i = 0; i < 8; i++) inbox.add("a".repeat(300));
        var sent = Correspondence.batch(inbox);
        assertEquals(6, sent.size());
        inbox.add(inbox.getFirst());
        Correspondence.acknowledge(inbox, sent);
        assertEquals(3, inbox.size());
        Correspondence.acknowledge(inbox, List.of("different"));
        assertEquals(3, inbox.size());
    }

    @Test void loadTwoKingProfile(@org.junit.jupiter.api.io.TempDir java.nio.file.Path directory) throws Exception {
        java.nio.file.Files.copy(java.nio.file.Path.of("config-examples/two-kings.json"), directory.resolve("config.json"));
        var profile = ModConfiguration.load(directory);
        assertEquals(List.of("north", "south"), profile.kings().stream().map(ModConfiguration.King::id).toList());
        assertTrue(profile.kings().stream().allMatch(ModConfiguration.King::enabled));
        assertFalse(profile.rules().allowPlayerHostility());
    }

    @Test void chroniclesRetainOnlyRecentActiveDaysAndWholeLines() {
        var chronicle = new com.swishhyy.artificialsovereignty.memory.Chronicle();
        for (int day = 0; day < 16; day++) chronicle.add(day, "trade");
        chronicle.add(15, "trade");
        String report = chronicle.recent(1200);
        assertEquals(14, report.lines().count());
        assertTrue(report.startsWith("day 15 {trade=2}"));
        assertFalse(report.contains("day 1 "));
        assertEquals("", chronicle.recent(5));
    }

    @Test void invalidLawCannotPartiallyChangeTheKingdom() {
        Government current = new Government();
        current.setLaw("old", "Original");
        var invalid = KingDecision.parse("""
            {"government":{"taxBread":5,"laws":{"old":""},
             "enforcement":{"missing":{"event":"armed","response":"warn"}}}}
            """);
        assertThrows(IllegalArgumentException.class, () -> GovernmentPlan.preview(current, invalid, 64));
        assertEquals(0, current.taxBread);
        assertEquals("Original", current.laws.get("old"));
        var valid = KingDecision.parse("""
            {"government":{"taxBread":5,"radius":99,
             "enforcement":{"old":{"event":"armed","response":"warn"}}}}
            """);
        var changed = GovernmentPlan.preview(current, valid, 64);
        assertEquals(64, changed.radius);
        assertEquals(5, changed.taxBread);
        assertTrue(current.enforcement.isEmpty());
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("""
            {"government":{"taxBread":0.5}}
            """));
    }

    @Test
    void unknownTopLevelFieldsAreDroppedAndReported() {
        var decision = KingDecision.parse("{\"objective\":\"wood\",\"activity\":\"chop\",\"c\":1}");
        org.junit.jupiter.api.Assertions.assertEquals("wood", decision.get("objective").getAsString());
        org.junit.jupiter.api.Assertions.assertFalse(decision.has("activity"));
        org.junit.jupiter.api.Assertions.assertEquals("[\"activity\",\"c\"]", decision.get(KingDecision.IGNORED).toString());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> KingDecision.parse("{\"a\":1,\"b\":1,\"c\":1,\"d\":1,\"e\":1,\"f\":1,\"g\":1,\"h\":1,\"i\":1}"));
    }

    @Test
    void misplacedJobStatesAndAssignAllAreMovedNotRejected() {
        var decision = KingDecision.parse("""
            {"behavior":{"id":"chop","initialState":"look","assignAll":true,
              "look":{"action":"observe","arguments":{},"onSuccess":"STOP","onFailure":"STOP"}}}""");
        assertTrue(decision.getAsJsonObject("behavior").getAsJsonObject("states").has("look"));
        assertTrue(decision.get("assignAll").getAsBoolean());
        var error = assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("""
            {"behavior":{"id":"x","initialState":"a","states":{"a":{"action":"settle","onSuccess":"STOP","onFailure":"STOP"}}}}"""));
        assertTrue(error.getMessage().contains("is a decision field"), error.getMessage());
    }

    @Test
    void decisionFieldsInsideAJobAndAJobInsideKingBehaviorAreMoved() {
        var nested = KingDecision.parse("""
            {"behavior":{"id":"chop","initialState":"look","titles":{"u":"Head"},
              "states":{"look":{"action":"observe","arguments":{},"onSuccess":"STOP","onFailure":"STOP"}}}}""");
        assertTrue(nested.has("titles") && !nested.getAsJsonObject("behavior").has("titles"));
        var royal = KingDecision.parse("""
            {"kingBehavior":{"id":"survey","initialState":"look",
              "states":{"look":{"action":"observe","arguments":{},"onSuccess":"STOP","onFailure":"STOP"}}}}""");
        assertEquals("survey", royal.get("kingBehavior").getAsString());
        assertEquals("survey", royal.getAsJsonObject("behavior").get("id").getAsString());
    }
}
