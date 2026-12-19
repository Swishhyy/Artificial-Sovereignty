package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.ConditionCatalog;
import com.swishhyy.artificialsovereignty.behavior.TemplateReferences;
import com.swishhyy.artificialsovereignty.behavior.WorkReport;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.llm.TemplatesField;
import com.swishhyy.artificialsovereignty.management.DepartmentOrder;
import com.swishhyy.artificialsovereignty.management.EmergencyField;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.management.TargetClaims;
import com.swishhyy.artificialsovereignty.management.TaskOrder;
import com.swishhyy.artificialsovereignty.management.TaskStatus;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import com.swishhyy.artificialsovereignty.world.behavior.CallStack;
import com.swishhyy.artificialsovereignty.world.behavior.SharedScopes;
import com.swishhyy.artificialsovereignty.world.management.EmergencyCoordinator;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class BehaviorManagementWave3Test {
    private static final String A = "00000000-0000-0000-0000-00000000000a";
    private static final String B = "00000000-0000-0000-0000-00000000000b";
    private static final String C = "00000000-0000-0000-0000-00000000000c";

    private static BehaviorMachine graph(String id, String states) {
        return BehaviorMachine.parse("{\"id\":\"" + id + "\",\"initialState\":\"a\",\"states\":{" + states + "}}");
    }

    private static String rejection(String json) {
        return assertThrows(IllegalArgumentException.class, () -> BehaviorMachine.parse(json)).getMessage();
    }

    private static void departments(Management board, String json) {
        board.applyDepartmentOrders(DepartmentOrder.parseAll(JsonParser.parseString(json)));
    }

    private static void tasks(Management board, String json) {
        board.applyTaskOrders(TaskOrder.parseAll(JsonParser.parseString(json)), 0);
    }

    private static CitizenState worker(KingdomState kingdom, String uuid, String template) {
        CitizenState worker = new CitizenState();
        worker.uuid = uuid;
        worker.assign(template);
        kingdom.workers.add(worker);
        return worker;
    }

    @Test void publishRejectsBadArgumentsWithFieldRuleAndExample() {
        String missing = rejection("{\"id\":\"x\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"find_block\",\"onSuccess\":\"STOP\"}}}");
        assertTrue(missing.startsWith("State 'a' field 'arguments': find_block needs 'block'") && missing.contains("e.g."), missing);
        String range = rejection("{\"id\":\"x\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"wait\",\"arguments\":{\"ticks\":\"5\"}}}}");
        assertTrue(range.contains("'ticks' must be a whole number 20-2400, got '5'"), range);
        String condition = rejection("{\"id\":\"x\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"check_condition\",\"arguments\":{\"condition\":\"sunny\"}}}}");
        assertTrue(condition.indexOf("e.g.") < condition.indexOf("allowed"), "the example survives truncation: " + condition);
        graph("ok", "\"a\":{\"action\":\"find_block\",\"arguments\":{\"block\":\"${kingdom.ore}\"},\"onSuccess\":\"STOP\"}");
        // Saved templates are re-checked structurally only, so newer argument rules never quarantine them.
        var legacy = new BehaviorMachine("old", "a", Map.of("a", new BehaviorMachine.State("find_block", null, "STOP", null)), null, null, null, null);
        BehaviorMachine.validate(legacy);
        assertThrows(IllegalArgumentException.class, () -> BehaviorMachine.validateForPublish(legacy));
    }

    @Test void conditionCatalogAndDayWindows() {
        assertTrue(ConditionCatalog.names().containsAll(List.of("time", "weather", "equipped", "storage_has", "project_progress",
            "citizens_nearby", "in_territory", "at_war", "relation", "emergency")));
        assertTrue(ConditionCatalog.withinDayWindow(0, 12000, 24000 * 3 + 100));
        assertFalse(ConditionCatalog.withinDayWindow(0, 12000, 13000));
        assertTrue(ConditionCatalog.withinDayWindow(18000, 2000, 1000), "windows wrap past midnight");
        assertTrue(ConditionCatalog.withinDayWindow(18000, 2000, 20000));
        assertFalse(ConditionCatalog.withinDayWindow(18000, 2000, 5000));
    }

    @Test void inheritanceMergesParentAndChild() {
        BehaviorMachine parent = BehaviorMachine.parse("{\"id\":\"base\",\"initialState\":\"a\",\"parameters\":{\"crop\":\"wheat\"},\"states\":{"
            + "\"a\":{\"action\":\"observe\",\"onSuccess\":\"b\"},\"b\":{\"action\":\"wait\",\"arguments\":{\"ticks\":\"40\"},\"onSuccess\":\"STOP\"}}}");
        BehaviorMachine child = BehaviorMachine.parse("{\"id\":\"night\",\"extends\":\"base\",\"parameters\":{\"crop\":\"carrot\"},"
            + "\"states\":{\"b\":{\"action\":\"sleep\",\"onSuccess\":\"STOP\"}}}");
        BehaviorMachine merged = BehaviorMachine.extend(parent, child);
        assertEquals("a", merged.initialState(), "options the child omits come from the parent");
        assertEquals("sleep", merged.states().get("b").action(), "the child's state overrides");
        assertEquals("observe", merged.states().get("a").action());
        assertEquals("carrot", merged.parametersOrEmpty().get("crop"));
        assertEquals("base", merged.parent());
        assertTrue(rejection("{\"id\":\"x\",\"extends\":\"x\"}").contains("'extends' must name another template"));
    }

    @Test void callTargetsMustExistAndNeverCycle() {
        BehaviorMachine helper = graph("helper", "\"a\":{\"action\":\"call\",\"arguments\":{\"template\":\"main\"},\"onSuccess\":\"STOP\"}");
        BehaviorMachine main = graph("main", "\"a\":{\"action\":\"call\",\"arguments\":{\"template\":\"helper\"},\"onSuccess\":\"STOP\"}");
        String missing = assertThrows(IllegalArgumentException.class, () -> TemplateReferences.check(main, Map.of())).getMessage();
        assertTrue(missing.contains("names template 'helper', which does not exist"), missing);
        String cycle = assertThrows(IllegalArgumentException.class, () -> TemplateReferences.check(main, Map.of("helper", helper))).getMessage();
        assertTrue(cycle.contains("main -> helper -> main"), cycle);
        BehaviorMachine self = graph("loop", "\"a\":{\"action\":\"call\",\"arguments\":{\"template\":\"loop\"},\"onSuccess\":\"STOP\"}");
        assertThrows(IllegalArgumentException.class, () -> TemplateReferences.check(self, Map.of()));
        BehaviorMachine leaf = graph("helper", "\"a\":{\"action\":\"observe\",\"onSuccess\":\"STOP\"}");
        TemplateReferences.check(main, Map.of("helper", leaf));
    }

    @Test void callStackSuspendsAndResumesTheCaller() {
        var kingdom = new KingdomState();
        BehaviorMachine callee = graph("fetch", "\"a\":{\"action\":\"observe\",\"onSuccess\":\"STOP\"}");
        CitizenState citizen = worker(kingdom, A, "main");
        citizen.arguments = Map.of("site", "north");
        citizen.blackboard().apply(Map.of("name", "loads", "value", "2"));
        CallStack.enter(citizen, "go", callee, Map.of());
        assertEquals("fetch", citizen.template);
        assertNull(citizen.variables, "a subroutine starts with fresh variables");
        assertNull(CallStack.takeResult(citizen, "a"), "no result for a fresh call");
        assertTrue(CallStack.returnToCaller(citizen, true));
        assertEquals("main", citizen.template);
        assertEquals("go", citizen.savedState);
        assertEquals("2", citizen.variables.get("loads"), "the caller's variables come back");
        assertEquals("north", citizen.arguments.get("site"));
        assertEquals(Boolean.TRUE, CallStack.takeResult(citizen, "go"));
        assertNull(CallStack.takeResult(citizen, "go"), "a result is consumed once");
        assertFalse(CallStack.returnToCaller(citizen, true), "not inside a call any more");
    }

    @Test void callStackRefusesRecursionAndDeepNesting() {
        var kingdom = new KingdomState();
        CitizenState citizen = worker(kingdom, A, "t0");
        for (int depth = 1; depth <= CallStack.MAX_DEPTH; depth++)
            CallStack.enter(citizen, "a", graph("t" + depth, "\"a\":{\"action\":\"observe\"}"), Map.of());
        assertThrows(IllegalArgumentException.class, () -> CallStack.enter(citizen, "a", graph("t9", "\"a\":{\"action\":\"observe\"}"), Map.of()));
        CitizenState other = worker(kingdom, B, "t0");
        CallStack.enter(other, "a", graph("t1", "\"a\":{\"action\":\"observe\"}"), Map.of());
        assertThrows(IllegalArgumentException.class, () -> CallStack.enter(other, "a", graph("t0", "\"a\":{\"action\":\"observe\"}"), Map.of()));
        other.assign("t5");
        assertNull(other.callStack, "a new assignment abandons the subroutine chain");
    }

    @Test void retiringACalleeFailsBackToTheCaller() {
        var kingdom = new KingdomState();
        TemplateLifecycle.publish(kingdom, graph("main", "\"a\":{\"action\":\"observe\",\"onSuccess\":\"STOP\"}"));
        BehaviorMachine callee = graph("fetch", "\"a\":{\"action\":\"observe\",\"onSuccess\":\"STOP\"}");
        TemplateLifecycle.publish(kingdom, callee);
        CitizenState citizen = worker(kingdom, A, "main");
        CallStack.enter(citizen, "a", callee, Map.of());
        assertTrue(TemplateLifecycle.retire(kingdom, "fetch").isEmpty(), "the citizen is not idled");
        assertEquals("main", citizen.template);
        assertEquals(Boolean.FALSE, CallStack.takeResult(citizen, "a"));
    }

    @Test void sharedScopesReadDepartmentKingdomAndTask() {
        var kingdom = new KingdomState();
        Management board = kingdom.management();
        departments(board, "{\"farm\":{\"members\":[\"" + A + "\"]}}");
        board.departments.get("farm").variables().apply(Map.of("name", "field", "value", "east"), 32);
        board.variables().apply(Map.of("name", "alarm", "value", "1"), Management.MAX_KINGDOM_VARIABLES);
        tasks(board, "[{\"id\":\"t1\",\"description\":\"bring bread\",\"args\":{\"item\":\"bread\"}}]");
        board.claim(A, template -> true);
        assertEquals("east", SharedScopes.read(kingdom, A, "dept", "field"));
        assertNull(SharedScopes.read(kingdom, B, "dept", "field"), "not in the department");
        assertEquals("1", SharedScopes.read(kingdom, B, "kingdom", "alarm"));
        assertEquals("t1", SharedScopes.read(kingdom, A, "task", "id"));
        assertEquals("bread", SharedScopes.read(kingdom, A, "task", "item"));
        assertNull(SharedScopes.read(kingdom, B, "task", "id"));
        assertTrue(board.summary(0, Map.of(A, "x"), t -> true).contains("kingdom variables {alarm=1}"));
    }

    @Test void sharedVariablesAreBounded() {
        var board = new Management();
        for (int i = 0; i < Management.MAX_KINGDOM_VARIABLES; i++) board.variables().apply(Map.of("name", "v" + i, "value", "x"), Management.MAX_KINGDOM_VARIABLES);
        String full = assertThrows(IllegalArgumentException.class,
            () -> board.variables().apply(Map.of("name", "extra", "value", "x"), Management.MAX_KINGDOM_VARIABLES)).getMessage();
        assertTrue(full.contains("reuse an existing name"), full);
    }

    @Test void emergencyPreemptsMembersAndRestoresTheirWork() {
        var kingdom = new KingdomState();
        TemplateLifecycle.publish(kingdom, graph("farm", "\"a\":{\"action\":\"observe\"}"));
        TemplateLifecycle.publish(kingdom, graph("defend", "\"a\":{\"action\":\"observe\"}"));
        TemplateLifecycle.publish(kingdom, graph("mine", "\"a\":{\"action\":\"observe\"}"));
        CitizenState farmer = worker(kingdom, A, "farm");
        farmer.arguments = Map.of("crop", "wheat");
        CitizenState idle = worker(kingdom, B, null);
        CitizenState outsider = worker(kingdom, C, "mine");
        departments(kingdom.management(), "{\"farm\":{\"members\":[\"" + A + "\",\"" + B + "\"],\"emergencyTemplate\":\"defend\"}}");
        assertEquals(0, EmergencyCoordinator.apply(kingdom), "nothing happens without an emergency");
        kingdom.management().emergency().start("raid", false, 3);
        assertEquals(2, EmergencyCoordinator.apply(kingdom));
        assertEquals("defend", farmer.template);
        assertEquals("defend", idle.template);
        assertEquals("mine", outsider.template, "only departments with an emergencyTemplate switch");
        assertEquals(0, EmergencyCoordinator.apply(kingdom), "applying again changes nothing");
        idle.assign("mine");
        kingdom.management().emergency().end();
        EmergencyCoordinator.apply(kingdom);
        assertEquals("farm", farmer.template);
        assertEquals("wheat", farmer.arguments.get("crop"));
        assertEquals("mine", idle.template, "a reassignment during the emergency is kept");
        assertNull(farmer.preemptedTemplate);
    }

    @Test void automaticEmergencyStartsOnAttackAndExpires() {
        var kingdom = new KingdomState();
        assertNull(EmergencyCoordinator.citizenAttacked(kingdom, "Zombie", 100, 1), "off unless the King enables it");
        kingdom.management().emergency().auto = true;
        assertNotNull(EmergencyCoordinator.citizenAttacked(kingdom, "Zombie", 100, 1));
        assertNull(EmergencyCoordinator.citizenAttacked(kingdom, "Zombie", 500, 1), "an ongoing emergency is only refreshed");
        assertNull(EmergencyCoordinator.expire(kingdom, 500 + 100));
        assertNotNull(EmergencyCoordinator.expire(kingdom, 500 + com.swishhyy.artificialsovereignty.management.Emergency.AUTO_CLEAR_TICKS));
        assertFalse(kingdom.management().emergency().active);
        kingdom.management().emergency().start("war", false, 2);
        assertNull(EmergencyCoordinator.expire(kingdom, 1_000_000), "a declared emergency lasts until the King ends it");
        assertTrue(kingdom.management().emergencyFor(A));
    }

    @Test void emergencyFieldValidates() {
        assertEquals(Boolean.TRUE, EmergencyField.parse(JsonParser.parseString("{\"active\":true,\"reason\":\"raid\"}")).active());
        assertThrows(IllegalArgumentException.class, () -> EmergencyField.parse(JsonParser.parseString("{}")));
        assertThrows(IllegalArgumentException.class, () -> EmergencyField.parse(JsonParser.parseString("{\"reason\":\"x\"}")));
        assertThrows(IllegalArgumentException.class, () -> EmergencyField.parse(JsonParser.parseString("{\"active\":\"yes\"}")));
        KingDecision.parse("{\"emergency\":{\"auto\":true}}");
    }

    @Test void officerOperationsStayInsideDelegatedAuthority() {
        var board = new Management();
        departments(board, "{\"farm\":{\"members\":[\"" + A + "\",\"" + B + "\",\"" + C + "\"],\"officers\":[\"" + A + "\"],"
            + "\"permissions\":[\"request_assistance\",\"respond_emergency\"],\"emergencyTemplate\":\"defend\","
            + "\"roles\":{\"foreman\":{\"permissions\":[\"distribute\"]},\"miner\":{\"template\":\"mine_v1\"}},"
            + "\"roleOf\":{\"" + B + "\":\"foreman\",\"" + C + "\":\"miner\"}},\"mine\":{\"members\":[]}}");
        assertEquals("farm", board.requestAssistance(A, "mine", "need hands", 0, 1), "the first request is allowed");
        assertThrows(IllegalArgumentException.class, () -> board.requestAssistance(A, null, "again", 10, 1), "rate limited");
        assertEquals("farm", board.requestAssistance(A, null, "again", Management.REQUEST_INTERVAL_TICKS, 1));
        assertTrue(board.departments.get("mine").requests.getFirst().contains("need hands"));
        Map<String, String> activity = new HashMap<>(Map.of(A, "x", C, "farm"));
        activity.put(B, null);
        assertEquals(Map.of(C, "mine_v1"), board.distribute(B, activity, t -> true), "a role can carry a permission");
        assertThrows(IllegalArgumentException.class, () -> board.distribute(A, activity, t -> true), "the officer lacks distribute");
        assertThrows(IllegalArgumentException.class, () -> board.declareEmergency(B, true), "the foreman lacks respond_emergency");
        assertEquals("farm", board.declareEmergency(A, true));
        assertTrue(board.emergencyFor(C) && !board.emergencyFor("someone-else"));
    }

    @Test void groupTasksCloseWhenTheLastHolderFinishes() {
        var board = new Management();
        tasks(board, "[{\"id\":\"wall\",\"description\":\"build the wall\",\"slots\":2}]");
        assertEquals("wall", board.claim(A, t -> true).id);
        assertEquals("wall", board.claim(B, t -> true).id, "a second slot is free");
        assertNull(board.claim(C, t -> true), "no third slot");
        board.finish(A, true, null, 1);
        assertEquals(TaskStatus.CLAIMED, board.tasks.get("wall").status);
        assertNull(board.claim(A, t -> true), "a finished member cannot rejoin");
        board.finish(B, true, "done", 1);
        assertEquals(TaskStatus.DONE, board.tasks.get("wall").status);
    }

    @Test void budgetsLimitDailyWithdrawals() {
        var board = new Management();
        departments(board, "{\"farm\":{\"members\":[\"" + A + "\"],\"budget\":{\"bread\":10}}}");
        var farm = board.departments.get("farm");
        assertEquals(10, farm.allowance("minecraft:bread", 4));
        farm.recordWithdrawal("minecraft:bread", 7, 4);
        assertEquals(3, farm.allowance("minecraft:bread", 4));
        assertEquals(10, farm.allowance("minecraft:bread", 5), "the allowance resets each day");
        assertEquals(Integer.MAX_VALUE, farm.allowance("minecraft:wheat", 4), "unbudgeted items are unlimited");
        assertEquals("{minecraft:bread=7/10}", farm.budgetUse(4));
    }

    @Test void targetClaimsKeepWorkersApart() {
        var claims = new TargetClaims();
        assertNull(claims.claim(A, 42L, 0));
        assertEquals(A, claims.claim(B, 42L, 10));
        assertNull(claims.claim(A, 42L, 20), "renewing your own claim");
        claims.release(A);
        assertNull(claims.claim(B, 42L, 30));
        assertNull(claims.claim(A, 42L, 30 + TargetClaims.LEASE_TICKS), "a lost worker's lease expires");
    }

    @Test void workReportsCountItemsFailuresAndKeepVersionTotals() {
        var report = new WorkReport(1);
        report.recordItems(Map.of("minecraft:oak_log", 4, "minecraft:bread", -1));
        report.recordNavigationFailure();
        report.recordDeath();
        report.recordIdle(200);
        report.recordFailureReason("fetch", "unknown item 'oak_lgo'");
        String summary = report.summary();
        assertTrue(summary.contains("produced={minecraft:oak_log=4}") && summary.contains("consumed={minecraft:bread=1}"), summary);
        assertTrue(summary.contains("navFailures=1") && summary.contains("deaths=1") && summary.contains("idle=200t"), summary);
        assertTrue(summary.contains("last error=fetch: unknown item"), summary);
        var kingdom = new KingdomState();
        TemplateLifecycle.publish(kingdom, graph("job", "\"a\":{\"action\":\"observe\"}"));
        TemplateLifecycle.report(kingdom, "job").recordDeath();
        TemplateLifecycle.publish(kingdom, graph("job", "\"a\":{\"action\":\"eat\"}"));
        assertTrue(kingdom.templateHistory().summary("job", 1).contains("deaths=1"), "the replaced version keeps its totals");
        assertNull(kingdom.templateHistory().summary("job", 2), "the live version has none yet");
        for (int i = 0; i < WorkReport.MAX_TRACKED_ITEMS + 3; i++) report.recordItems(Map.of("minecraft:item" + i, 1));
        assertTrue(report.summary().contains("other="), "distinct items are bounded");
    }

    @Test void templatesFieldValidatesNewOperations() {
        var field = new TemplatesField();
        field.validate(JsonParser.parseString("{\"copy\":{\"b\":\"a\"},\"share\":{\"king\":\"king_2\",\"templates\":[\"a\"]},"
            + "\"adopt\":{\"king_2:a\":\"a2\"},\"compare\":[\"a\",\"a@2\"]}"));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("{\"copy\":{\"a\":\"a\"}}")));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("{\"adopt\":{\"a\":\"b\"}}")));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("{\"compare\":[\"a@x\"]}")));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("{\"share\":{\"king\":\"king_2\",\"templates\":[]}}")));
    }

    @Test void decisionErrorsNameTheFieldAndGiveAnExample() {
        String text = assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"objective\":5}")).getMessage();
        assertTrue(text.startsWith("Field 'objective' must be a JSON string") && text.contains("e.g."), text);
        String knowledge = assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"knowledge\":\"recipe:bread\"}")).getMessage();
        assertTrue(knowledge.contains("Field 'knowledge' must be a JSON array"), knowledge);
        String radius = assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"government\":{\"radius\":3}}")).getMessage();
        assertTrue(radius.contains("government.radius") && radius.contains("8-256"), radius);
        String rule = assertThrows(IllegalArgumentException.class,
            () -> KingDecision.parse("{\"government\":{\"enforcement\":{\"peace\":{\"response\":\"warn\"}}}}")).getMessage();
        assertTrue(rule.contains("government.enforcement.peace.event"), rule);
        String map = assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"titles\":[\"x\"]}")).getMessage();
        assertTrue(map.contains("Field 'titles' must be a JSON object"), map);
    }
    /** Templates the dedicated-server smoke scripts publish must keep passing the publish-time argument rules. */
    @Test void smokeScriptTemplatesStillPublish() {
        String state = "\"onSuccess\":\"STOP\",\"onFailure\":\"STOP\"";
        String[] steps = {
            "{\"action\":\"craft\",\"arguments\":{\"item\":\"oak_planks\"}," + state + "}",
            "{\"action\":\"find_block\",\"arguments\":{\"block\":\"wheat\",\"mature\":\"true\"}," + state + "}",
            "{\"action\":\"wait\",\"arguments\":{\"ticks\":\"20\"}," + state + "}",
            "{\"action\":\"harvest\"," + state + "}",
            "{\"action\":\"trade\",\"arguments\":{\"king\":\"rival\",\"offer\":\"seed\"}," + state + "}",
            "{\"action\":\"furnace\",\"arguments\":{\"operation\":\"input\",\"item\":\"raw_iron\"}," + state + "}",
            "{\"action\":\"interact\",\"arguments\":{\"operation\":\"plant_carrot\",\"dx\":\"-1\",\"dy\":\"-1\"}," + state + "}",
            "{\"action\":\"place_block\",\"arguments\":{\"item\":\"oak_door\",\"dx\":\"1\"}," + state + "}",
            "{\"action\":\"check_condition\",\"arguments\":{\"condition\":\"block\",\"block\":\"carrots\",\"dx\":\"-1\"}," + state + "}",
            "{\"action\":\"breed\",\"arguments\":{\"species\":\"cow\",\"radius\":\"16\"}," + state + "}",
            "{\"action\":\"select_tool\",\"arguments\":{\"block\":\"oak_log\"}," + state + "}",
            "{\"action\":\"fell_tree\",\"arguments\":{\"radius\":\"12\"}," + state + "}",
            "{\"action\":\"move_to\",\"arguments\":{\"target\":\"block\"}," + state + "}",
            "{\"action\":\"stonecut\",\"arguments\":{\"item\":\"stone\",\"output\":\"stone_bricks\"}," + state + "}",
            "{\"action\":\"shear\",\"arguments\":{\"radius\":\"16\"}," + state + "}",
            "{\"action\":\"collect_items\",\"arguments\":{\"item\":\"white_wool\"}," + state + "}",
            "{\"action\":\"claim_task\",\"arguments\":{}," + state + "}",
            "{\"action\":\"travel\",\"arguments\":{\"x\":\"100\",\"z\":\"0\"}," + state + "}",
            "{\"action\":\"explore\",\"arguments\":{\"direction\":\"east\",\"distance\":\"16\"}," + state + "}",
            "{\"action\":\"light_portal\",\"arguments\":{\"x\":\"1\",\"y\":\"64\",\"z\":\"2\"}," + state + "}",
            "{\"action\":\"equip\",\"arguments\":{\"item\":\"iron_sword\"}," + state + "}",
            "{\"action\":\"attack\",\"arguments\":{}," + state + "}",
            "{\"action\":\"inventory_storage\",\"arguments\":{\"name\":\"src\"}," + state + "}",
            "{\"action\":\"haul\",\"arguments\":{\"from\":\"src\",\"to\":\"dst\",\"item\":\"cobblestone\",\"count\":\"8\"}," + state + "}"};
        for (String step : steps) graph("smoke", "\"a\":" + step);
        BehaviorMachine.parse("{\"id\":\"chores\",\"initialState\":\"done\",\"parameters\":{\"note\":\"none\"},\"states\":{"
            + "\"done\":{\"action\":\"finish_task\",\"arguments\":{\"outcome\":\"done\",\"note\":\"${note}\"}," + state + "}}}");
    }

    @Test void malformedDecisionShapesNameTheField() {
        for (String json : List.of("{\"behavior\":\"x\"}", "{\"behavior\":null}", "{\"blueprint\":null}", "{\"blueprint\":5}",
                "{\"offers\":5}", "{\"membership\":{\"Steve\":5}}", "{\"assignAll\":\"yes\"}", "{\"recruit\":0.5}")) {
            String key = json.substring(2, json.indexOf('"', 2));
            String message = assertThrows(IllegalArgumentException.class, () -> KingDecision.parse(json), json).getMessage();
            assertTrue(message.contains(key), json + " -> " + message);
        }
    }
}
