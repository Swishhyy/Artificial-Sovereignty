package com.swishhyy.artificialsovereignty;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter;
import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.Blackboard;
import com.swishhyy.artificialsovereignty.behavior.TemplateHistory;
import com.swishhyy.artificialsovereignty.behavior.WorkReport;
import com.swishhyy.artificialsovereignty.llm.AssignField;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.llm.TemplatesField;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import com.swishhyy.artificialsovereignty.world.decision.AssignHandler;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.TemplatesHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import static org.junit.jupiter.api.Assertions.*;

class BehaviorEngineTest {
    /** Scripted adapter: actions answer from a function, condition probes are recorded separately. */
    private static final class Script implements BehaviorInterpreter.ActionAdapter {
        final List<String> actions = new ArrayList<>();
        final List<Map<String, String>> arguments = new ArrayList<>();
        final List<String> checks = new ArrayList<>();
        Function<String, Outcome> outcome = action -> Outcome.SUCCESS;
        Function<Map<String, String>, Boolean> condition = c -> false;

        @Override public Outcome perform(String primitive, Map<String, String> args) {
            actions.add(primitive);
            arguments.add(args);
            return outcome.apply(primitive);
        }

        @Override public boolean check(Map<String, String> args) {
            checks.add(args.get("condition"));
            return condition.apply(args);
        }
    }

    private static BehaviorMachine machine(String states) {
        return BehaviorMachine.parse("{\"id\":\"t\",\"initialState\":\"a\",\"states\":{" + states + "}}");
    }

    private static String message(String json) {
        return assertThrows(IllegalArgumentException.class, () -> BehaviorMachine.parse(json)).getMessage();
    }

    @Test void legacyTemplatesStayValidAndEqual() {
        String json = "{\"id\":\"old\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"observe\",\"arguments\":{},\"onSuccess\":\"STOP\"}}}";
        BehaviorMachine machine = BehaviorMachine.parse(json);
        assertNull(machine.states().get("a").timeoutTicks());
        assertEquals(0, machine.states().get("a").timeout());
        assertFalse(new Gson().toJson(machine).contains("timeoutTicks"), "omitted options stay out of saves and recalled designs");
        assertTrue(machine.interruptsOrEmpty().isEmpty());
        assertEquals(machine, BehaviorMachine.parse(json));
    }

    @Test void validationNamesStateFieldAndAllowedValues() {
        String unknownAction = message("{\"id\":\"x\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"dig\"}}}");
        assertTrue(unknownAction.contains("State 'a' field 'action'") && unknownAction.contains("observe"), unknownAction);
        String badTarget = message("{\"id\":\"x\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"observe\",\"onFailure\":\"b\"}}}");
        assertTrue(badTarget.contains("field 'onFailure'") && badTarget.contains("STOP or one of [a]"), badTarget);
        String range = message("{\"id\":\"x\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"observe\",\"timeoutTicks\":5}}}");
        assertTrue(range.contains("'timeoutTicks' must be a whole number 20-2400"), range);
        String typo = message("{\"id\":\"x\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"observe\",\"timeout\":40}}}");
        assertTrue(typo.contains("unknown field 'timeout'") && typo.contains("timeoutTicks"), typo);
        String reference = message("{\"id\":\"x\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"find_block\",\"arguments\":{\"block\":\"${ore}\"}}}}");
        assertTrue(reference.contains("${ore}"), reference);
        String interrupt = message("{\"id\":\"x\",\"initialState\":\"a\",\"interrupts\":[{\"when\":{\"condition\":\"hungry\"},\"to\":\"z\"}],"
            + "\"states\":{\"a\":{\"action\":\"observe\"}}}");
        assertTrue(interrupt.contains("interrupts[0] field 'to'"), interrupt);
        String orphanTimeout = message("{\"id\":\"x\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"observe\",\"onTimeout\":\"a\"}}}");
        assertTrue(orphanTimeout.contains("needs 'timeoutTicks'"), orphanTimeout);
    }

    @Test void timeoutFailsOverAfterGameTicks() {
        var interpreter = new BehaviorInterpreter(machine(
            "\"a\":{\"action\":\"move_to\",\"timeoutTicks\":60,\"onTimeout\":\"b\",\"onFailure\":\"STOP\"},"
            + "\"b\":{\"action\":\"observe\",\"onSuccess\":\"STOP\"}"));
        var script = new Script();
        script.outcome = action -> action.equals("move_to") ? Outcome.RUNNING : Outcome.SUCCESS;
        var report = new WorkReport();
        for (long now = 0; now < 60; now += 20) interpreter.tick(script, 8, now, report);
        assertEquals("a", interpreter.currentState());
        long entries = interpreter.entries();
        interpreter.tick(script, 8, 60, report);
        assertTrue(interpreter.finished());
        assertTrue(interpreter.entries() > entries);
        assertEquals(List.of("move_to", "move_to", "move_to", "observe"), script.actions);
        assertTrue(report.summary().contains("timeouts=1"), report.summary());
        assertTrue(interpreter.drainNotices().getFirst().contains("timed out"));
    }

    @Test void retriesRepeatTheStateOncePerTickBeforeFailingOver() {
        var interpreter = new BehaviorInterpreter(machine(
            "\"a\":{\"action\":\"mine_block\",\"maxRetries\":2,\"onFailure\":\"b\"},\"b\":{\"action\":\"observe\",\"onSuccess\":\"STOP\"}"));
        var script = new Script();
        script.outcome = action -> action.equals("mine_block") ? Outcome.FAILURE : Outcome.SUCCESS;
        assertEquals(1, interpreter.tick(script, 8, 0, null));
        assertEquals(1, interpreter.tick(script, 8, 20, null));
        assertEquals("a", interpreter.currentState());
        interpreter.tick(script, 8, 40, null);
        assertTrue(interpreter.finished());
        assertEquals(List.of("mine_block", "mine_block", "mine_block", "observe"), script.actions);
    }

    @Test void cooldownDelaysReentryAndCountsAsWaiting() {
        var interpreter = new BehaviorInterpreter(machine("\"a\":{\"action\":\"harvest\",\"cooldownTicks\":100,\"onSuccess\":\"a\"}"));
        var script = new Script();
        var report = new WorkReport();
        interpreter.tick(script, 8, 0, report);
        assertEquals(1, script.actions.size(), "self-loop waits for its cooldown instead of spinning");
        for (long now = 20; now < 100; now += 20) interpreter.tick(script, 8, now, report);
        assertEquals(1, script.actions.size());
        interpreter.tick(script, 8, 100, report);
        assertEquals(2, script.actions.size());
        assertTrue(report.summary().contains("waited=80t"), report.summary());
        assertTrue(report.summary().contains("done=2"), report.summary());
    }

    @Test void transitionsAreCheckedInOrderOnSuccessOnly() {
        var interpreter = new BehaviorInterpreter(machine(
            "\"a\":{\"action\":\"observe\",\"onSuccess\":\"c\",\"onFailure\":\"STOP\",\"transitions\":["
            + "{\"when\":{\"condition\":\"hungry\"},\"to\":\"b\"},{\"when\":{\"condition\":\"has_bed\"},\"to\":\"d\"}]},"
            + "\"b\":{\"action\":\"eat\",\"onSuccess\":\"STOP\"},\"c\":{\"action\":\"wait\",\"onSuccess\":\"STOP\"},"
            + "\"d\":{\"action\":\"sleep\",\"onSuccess\":\"STOP\"}"));
        var script = new Script();
        script.condition = c -> c.get("condition").equals("has_bed");
        interpreter.tick(script, 8, 0, null);
        assertEquals(List.of("hungry", "has_bed"), script.checks);
        assertEquals(List.of("observe", "sleep"), script.actions);

        var fallback = new BehaviorInterpreter(machine(
            "\"a\":{\"action\":\"observe\",\"onSuccess\":\"c\",\"transitions\":[{\"when\":{\"condition\":\"hungry\"},\"to\":\"b\"}]},"
            + "\"b\":{\"action\":\"eat\",\"onSuccess\":\"STOP\"},\"c\":{\"action\":\"wait\",\"onSuccess\":\"STOP\"}"));
        var second = new Script();
        fallback.tick(second, 8, 0, null);
        assertEquals(List.of("observe", "wait"), second.actions, "no transition holds -> onSuccess");
    }

    @Test void transitionChecksRespectTheStepBudgetAndResumeNextTick() {
        var interpreter = new BehaviorInterpreter(machine(
            "\"a\":{\"action\":\"observe\",\"onSuccess\":\"STOP\",\"transitions\":["
            + "{\"when\":{\"condition\":\"hungry\"},\"to\":\"b\"},{\"when\":{\"condition\":\"has_bed\"},\"to\":\"b\"}]},"
            + "\"b\":{\"action\":\"eat\",\"onSuccess\":\"STOP\"}"));
        var script = new Script();
        script.condition = c -> c.get("condition").equals("has_bed");
        assertEquals(1, interpreter.tick(script, 1, 0, null));
        assertEquals(1, interpreter.tick(script, 1, 20, null));
        assertEquals(1, interpreter.tick(script, 1, 40, null));
        assertEquals("b", interpreter.currentState());
        assertEquals(List.of("observe"), script.actions, "the successful action is not repeated while choosing");
        interpreter.tick(script, 1, 60, null);
        assertTrue(interpreter.finished());
    }

    @Test void interruptsJumpByPriorityAtTheConfiguredInterval() {
        var interpreter = new BehaviorInterpreter(BehaviorMachine.parse("""
            {"id":"guard","initialState":"work","interruptEveryTicks":40,
             "interrupts":[{"when":{"condition":"hostile_nearby"},"to":"flee"},{"when":{"condition":"hungry"},"to":"eat"}],
             "states":{"work":{"action":"move_to","onSuccess":"work"},
                       "flee":{"action":"move_to","arguments":{"target":"king"},"onSuccess":"work"},
                       "eat":{"action":"eat","onSuccess":"work"}}}
            """));
        var script = new Script();
        script.outcome = action -> Outcome.RUNNING;
        script.condition = c -> true;
        interpreter.tick(script, 8, 0, null);
        assertEquals("flee", interpreter.currentState(), "first interrupt in list order wins");
        assertEquals(List.of("hostile_nearby"), script.checks);
        interpreter.tick(script, 8, 20, null);
        assertEquals(1, script.checks.size(), "not re-checked before the interval");
        interpreter.tick(script, 8, 40, null);
        assertEquals(List.of("hostile_nearby", "hostile_nearby"), script.checks, "a holding higher interrupt keeps its handler running");
        assertEquals("flee", interpreter.currentState());
        script.condition = c -> c.get("condition").equals("hungry");
        interpreter.tick(script, 8, 80, null);
        assertEquals("eat", interpreter.currentState());
    }

    @Test void parametersArgumentsAndVariablesAreSubstituted() {
        BehaviorMachine machine = BehaviorMachine.parse("""
            {"id":"miner","initialState":"find","parameters":{"ore":"stone","radius":"8"},
             "states":{"find":{"action":"find_block","arguments":{"block":"${ore}","radius":"${radius}"},"onSuccess":"mark"},
                       "mark":{"action":"set_var","arguments":{"name":"radius","value":"4"},"onSuccess":"again"},
                       "again":{"action":"find_block","arguments":{"block":"${ore}","radius":"${radius}"},"onSuccess":"STOP"}}}
            """);
        var variables = new Blackboard();
        var interpreter = new BehaviorInterpreter(machine, null, variables, Map.of("ore", "iron_ore", "undeclared", "x"));
        var script = new Script();
        script.outcome = action -> {
            if (action.equals("set_var")) variables.apply(script.arguments.getLast());
            return Outcome.SUCCESS;
        };
        interpreter.tick(script, 8, 0, null);
        assertEquals(Map.of("block", "iron_ore", "radius", "8"), script.arguments.get(0));
        assertEquals(Map.of("block", "iron_ore", "radius", "4"), script.arguments.get(2), "variables shadow parameters");
    }

    @Test void unresolvedVariableFailsTheStateWithANotice() {
        var interpreter = new BehaviorInterpreter(machine(
            "\"a\":{\"action\":\"set_var\",\"arguments\":{\"name\":\"n\",\"value\":\"1\"},\"onSuccess\":\"b\"},"
            + "\"b\":{\"action\":\"send_message\",\"arguments\":{\"text\":\"${n}\"},\"onFailure\":\"STOP\"}"), "b");
        var script = new Script();
        interpreter.tick(script, 8, 0, null);
        assertTrue(interpreter.finished());
        assertTrue(script.actions.isEmpty(), "the primitive never receives a literal ${n}");
        assertTrue(interpreter.drainNotices().getFirst().contains("${n} has no value"));
    }

    @Test void variableConditionsNeedNoWorldCheck() {
        var variables = new Blackboard();
        variables.apply(Map.of("name", "count", "value", "2"));
        variables.apply(Map.of("name", "count", "add", "1"));
        var interpreter = new BehaviorInterpreter(machine(
            "\"a\":{\"action\":\"check_condition\",\"arguments\":{\"condition\":\"var\",\"name\":\"count\",\"at_least\":\"3\"},"
            + "\"onSuccess\":\"STOP\",\"onFailure\":\"STOP\",\"transitions\":[{\"when\":{\"condition\":\"var\",\"name\":\"count\",\"equals\":\"3\"},\"to\":\"b\"}]},"
            + "\"b\":{\"action\":\"observe\",\"onSuccess\":\"STOP\"}"), null, variables, Map.of());
        var script = new Script();
        interpreter.tick(script, 8, 0, null);
        assertTrue(script.checks.isEmpty());
        assertEquals(List.of("observe"), script.actions);
    }

    @Test void instantFailureCycleStopsTheWorkerWithAReason() {
        var interpreter = new BehaviorInterpreter(machine(
            "\"a\":{\"action\":\"find_block\",\"arguments\":{\"block\":\"stone\"},\"onFailure\":\"b\"},\"b\":{\"action\":\"mine_block\",\"onFailure\":\"a\"}"));
        var script = new Script();
        script.outcome = action -> Outcome.FAILURE;
        interpreter.tick(script, 8, 0, null);
        assertEquals(List.of("find_block", "mine_block", "find_block"), script.actions);
        interpreter.tick(script, 8, 20, null);
        assertEquals(4, script.actions.size(), "a detected loop is throttled to one attempt per tick");
        for (long now = 40; now < BehaviorInterpreter.ZERO_PROGRESS_STOP_TICKS; now += 20) interpreter.tick(script, 8, now, null);
        assertFalse(interpreter.finished(), "the world may still change, e.g. a trading partner arriving");
        interpreter.tick(script, 8, BehaviorInterpreter.ZERO_PROGRESS_STOP_TICKS, null);
        assertTrue(interpreter.finished());
        assertTrue(interpreter.stopReason().contains("failed instantly"), interpreter.stopReason());

        var persistent = new BehaviorInterpreter(machine("\"a\":{\"action\":\"find_block\",\"arguments\":{\"block\":\"stone\"},\"onFailure\":\"a\"}"));
        for (long now = 0; now <= BehaviorInterpreter.ZERO_PROGRESS_STOP_TICKS + 20; now += 20) persistent.tick(script, 1, now, null);
        assertTrue(persistent.finished(), "detected across ticks when the step budget is 1");

        var recovering = new BehaviorInterpreter(machine("\"a\":{\"action\":\"trade\",\"arguments\":{\"king\":\"king_2\",\"offer\":\"lunch\"},\"onFailure\":\"a\",\"onSuccess\":\"STOP\"}"));
        for (long now = 0; now < 1000; now += 20) recovering.tick(script, 8, now, null);
        script.outcome = action -> Outcome.SUCCESS;
        recovering.tick(script, 8, 1000, null);
        assertTrue(recovering.finished());
        assertNull(recovering.stopReason(), "a polling loop that eventually succeeds finishes normally");

        script.outcome = action -> Outcome.FAILURE;
        var paced = new BehaviorInterpreter(machine("\"a\":{\"action\":\"find_block\",\"arguments\":{\"block\":\"stone\"},\"cooldownTicks\":40,\"onFailure\":\"a\"}"));
        for (long now = 0; now < 400; now += 20) paced.tick(script, 8, now, null);
        assertFalse(paced.finished(), "a cooldown is progress in time, not a zero-progress loop");
    }

    @Test void stepBudgetCapsActionsAndChecksTogether() {
        var interpreter = new BehaviorInterpreter(BehaviorMachine.parse("""
            {"id":"cap","initialState":"a","interrupts":[{"when":{"condition":"hungry"},"to":"b"},{"when":{"condition":"has_bed"},"to":"b"}],
             "states":{"a":{"action":"observe","onSuccess":"a"},"b":{"action":"eat","onSuccess":"a"}}}
            """));
        var script = new Script();
        assertEquals(3, interpreter.tick(script, 3, 0, null));
        assertEquals(2, script.checks.size());
        assertEquals(1, script.actions.size());
    }

    @Test void reportTracksCompletionsAndAverageLapTicks() {
        var interpreter = new BehaviorInterpreter(machine(
            "\"a\":{\"action\":\"move_to\",\"onSuccess\":\"b\"},\"b\":{\"action\":\"observe\",\"onSuccess\":\"a\"}"));
        var script = new Script();
        var report = new WorkReport(3);
        script.outcome = action -> Outcome.RUNNING;
        interpreter.tick(script, 8, 0, report);
        script.outcome = action -> Outcome.SUCCESS;
        interpreter.tick(script, 2, 40, report);
        assertEquals("v3 success=2 failure=0 done=1 avg=40t", report.summary());
        report.revise(4);
        assertEquals("v4 success=0 failure=0 prior v3 success=2 failure=0 done=1 avg=40t", report.summary());
    }

    @Test void blackboardIsBounded() {
        var variables = new Blackboard();
        for (int i = 0; i < Blackboard.MAX_VARIABLES; i++) variables.apply(Map.of("name", "v" + i, "value", "x"));
        assertThrows(IllegalArgumentException.class, () -> variables.apply(Map.of("name", "extra", "value", "x")));
        assertThrows(IllegalArgumentException.class, () -> variables.apply(Map.of("name", "v0", "value", "x".repeat(129))));
        assertThrows(IllegalArgumentException.class, () -> variables.apply(Map.of("name", "v0", "add", "5000")));
        assertThrows(IllegalArgumentException.class, () -> variables.apply(Map.of("name", "bad name", "value", "x")));
    }

    private static BehaviorMachine template(String id, String action) {
        return BehaviorMachine.parse("{\"id\":\"" + id + "\",\"initialState\":\"a\",\"parameters\":{\"ore\":\"stone\"},"
            + "\"states\":{\"a\":{\"action\":\"" + action + "\",\"onSuccess\":\"STOP\"}}}");
    }

    private static CitizenState worker(KingdomState state, String uuid, String template) {
        var citizen = new CitizenState();
        citizen.uuid = uuid;
        citizen.assign(template, Map.of("ore", "iron_ore"));
        state.workers.add(citizen);
        return citizen;
    }

    @Test void historyKeepsFiveVersionsAndRollbackRepublishes() {
        var state = new KingdomState();
        for (String action : List.of("observe", "eat", "sleep", "wait", "unequip", "collect_items"))
            TemplateLifecycle.publish(state, template("job", action));
        assertEquals(6, state.templateHistory().current("job"));
        assertThrows(IllegalArgumentException.class, () -> state.templateHistory().version("job", 1));
        var worker = worker(state, "w1", "job");
        worker.blackboard().apply(Map.of("name", "n", "value", "1"));
        assertEquals(7, TemplateLifecycle.publish(state, state.templateHistory().version("job", 3)));
        assertEquals("sleep", state.templates.get("job").states().get("a").action());
        assertEquals(7, TemplateLifecycle.report(state, "job").revision());
        assertEquals(Map.of("ore", "iron_ore"), worker.arguments, "declared arguments survive a revision restart");
        assertNull(worker.variables, "a revision restart clears variables");
        assertEquals(7, TemplateLifecycle.publish(state, template("job", "sleep")), "identical graph is not a new version");
    }

    @Test void retireIdlesWorkersAndTheKingSafely() {
        var state = new KingdomState();
        TemplateLifecycle.publish(state, template("job", "observe"));
        TemplateLifecycle.publish(state, template("other", "eat"));
        var worker = worker(state, "w1", "job");
        var bystander = worker(state, "w2", "other");
        state.kingBehavior.assign("job");
        assertEquals(List.of("w1", "king"), TemplateLifecycle.retire(state, "job"));
        assertNull(worker.template);
        assertNull(state.kingBehavior.template);
        assertEquals("other", bystander.template);
        assertFalse(state.templates.containsKey("job"));
        assertEquals(0, state.templateHistory().current("job"));
    }

    @Test void oldSavesWithoutHistoryAreSeeded() {
        var state = new Gson().fromJson("{\"templates\":{}}", KingdomState.class);
        state.templateHistory = null;
        state.templates.put("job", template("job", "observe"));
        assertEquals(2, TemplateLifecycle.publish(state, template("job", "eat")));
        assertEquals("observe", state.templateHistory().version("job", 1).states().get("a").action());
    }

    @Test void assignArgumentsMustBeDeclaredParameters() {
        TemplateLifecycle.validateArguments(template("job", "observe"), Map.of("ore", "gold_ore"));
        var error = assertThrows(IllegalArgumentException.class,
            () -> TemplateLifecycle.validateArguments(template("job", "observe"), Map.of("target", "x")));
        assertTrue(error.getMessage().contains("declared: [ore]"), error.getMessage());
    }

    @Test void decisionFieldsValidateStructure() {
        var assign = new AssignField();
        assign.validate(JsonParser.parseString("{\"u1\":{\"template\":\"job\",\"args\":{\"ore\":\"iron_ore\"}}}"));
        assertThrows(IllegalArgumentException.class, () -> assign.validate(JsonParser.parseString("{\"u1\":\"job\"}")));
        assertThrows(IllegalArgumentException.class, () -> assign.validate(JsonParser.parseString("{\"u1\":{\"template\":\"job\",\"extra\":1}}")));
        assertThrows(IllegalArgumentException.class, () -> assign.validate(JsonParser.parseString("{\"u1\":{\"template\":\"job\",\"args\":{\"ore\":5}}}")));

        var templates = new TemplatesField();
        templates.validate(JsonParser.parseString("{\"rollback\":{\"job\":2},\"retire\":[\"old\"]}"));
        assertThrows(IllegalArgumentException.class, () -> templates.validate(JsonParser.parseString("{\"rollback\":{\"job\":1.5}}")));
        assertThrows(IllegalArgumentException.class, () -> templates.validate(JsonParser.parseString("{\"rollback\":{\"job\":2},\"retire\":[\"job\"]}")));
        assertThrows(IllegalArgumentException.class, () -> templates.validate(JsonParser.parseString("{\"delete\":[\"job\"]}")));
        assertDoesNotThrow(() -> KingDecision.parse("{\"templates\":{\"retire\":[\"job\"]},\"assign\":{}}"));
    }

    @Test void engineStateSurvivesASaveRoundTrip(@TempDir Path directory) throws Exception {
        var state = new KingdomState();
        TemplateLifecycle.publish(state, BehaviorMachine.parse("""
            {"id":"guard","initialState":"a","parameters":{"radius":"12"},"interruptEveryTicks":40,
             "interrupts":[{"when":{"condition":"hostile_nearby","radius":"${radius}"},"to":"a"}],
             "states":{"a":{"action":"observe","timeoutTicks":40,"maxRetries":2,"cooldownTicks":60,
               "transitions":[{"when":{"condition":"hungry"},"to":"STOP"}]}}}
            """));
        var citizen = worker(state, "w1", "guard");
        citizen.blackboard().apply(Map.of("name", "n", "value", "3"));
        Path file = directory.resolve("artificial-sovereignty.json");
        WorldStateStore.save(file, new java.util.HashMap<>(Map.of("king_1", state)), 0);
        var loaded = WorldStateStore.load(file, 1).kingdoms().get("king_1");
        assertEquals(state.templates.get("guard"), loaded.templates.get("guard"));
        assertEquals(1, loaded.templateHistory().current("guard"));
        assertEquals("3", loaded.workers.getFirst().blackboard().get("n"));
        assertEquals(Map.of("ore", "iron_ore"), loaded.workers.getFirst().arguments);
    }

    private static DecisionContext context(KingdomState state, List<String> events) {
        var config = ModConfiguration.defaults();
        return new DecisionContext(null, config, config.kings().getFirst(), state, Map.of(), (id, category, summary) -> events.add(category + ": " + summary));
    }

    @Test void rollbackResolvedInPrepareSurvivesASameDecisionRepublish() {
        var state = new KingdomState();
        for (String action : List.of("observe", "eat", "sleep", "wait", "unequip", "collect_items"))
            TemplateLifecycle.publish(state, template("job", action));
        var events = new ArrayList<String>();
        Runnable apply = new TemplatesHandler().prepare(context(state, events), JsonParser.parseString("{\"rollback\":{\"job\":2}}"));
        TemplateLifecycle.publish(state, template("job", "unequip_armor"));
        assertThrows(IllegalArgumentException.class, () -> state.templateHistory().version("job", 2));
        apply.run();
        assertEquals("eat", state.templates.get("job").states().get("a").action());
        assertEquals(List.of("template: Rolled back job to v2 as v8"), events);
        assertThrows(IllegalArgumentException.class, () -> new TemplatesHandler().prepare(context(state, events),
            JsonParser.parseString("{\"retire\":[\"missing\"]}")));
    }

    @Test void assignmentRetiredInTheSameDecisionIsSkipped() {
        var state = new KingdomState();
        TemplateLifecycle.publish(state, template("job", "observe"));
        var citizen = worker(state, "w1", null);
        var events = new ArrayList<String>();
        Runnable assign = new AssignHandler().prepare(context(state, events),
            JsonParser.parseString("{\"w1\":{\"template\":\"job\",\"args\":{\"ore\":\"coal_ore\"}}}"));
        Runnable retire = new TemplatesHandler().prepare(context(state, events), JsonParser.parseString("{\"retire\":[\"job\"]}"));
        retire.run();
        assign.run();
        assertNull(citizen.template);
        assertTrue(events.getLast().startsWith("assignment_skipped"), events.toString());
        new AssignHandler().prepare(context(state, events), JsonParser.parseString("{\"stranger\":{\"template\":\"job\"}}")).run();
        assertTrue(events.getLast().contains("assign skipped [stranger]"), events.toString());
    }

    @Test void pendingTransitionChoiceSurvivesARestartWithoutRepeatingTheAction() {
        String states = "\"a\":{\"action\":\"observe\",\"onSuccess\":\"STOP\",\"transitions\":["
            + "{\"when\":{\"condition\":\"has_bed\"},\"to\":\"b\"}]},"
            + "\"b\":{\"action\":\"eat\",\"onSuccess\":\"STOP\"}";
        var interpreter = new BehaviorInterpreter(machine(states));
        var script = new Script();
        script.condition = c -> true;
        interpreter.tick(script, 1, 0, null);
        String token = interpreter.resumeToken();
        assertEquals("a", interpreter.currentState());
        assertNotEquals("a", token, "the save must record that a's action already succeeded");
        var resumed = new BehaviorInterpreter(machine(states), token);
        var after = new Script();
        after.condition = c -> true;
        resumed.tick(after, 8, 20, null);
        assertEquals(List.of("eat"), after.actions);
    }

    @Test void migratedTemplatesContinueTheirReportRevisionNumber() {
        var history = new com.swishhyy.artificialsovereignty.behavior.TemplateHistory();
        var old = machine("\"a\":{\"action\":\"observe\",\"onSuccess\":\"STOP\"}");
        history.publish(old);
        history.continueFrom(old.id(), 4);
        assertEquals(4, history.current(old.id()));
        assertEquals(5, history.publish(machine("\"a\":{\"action\":\"wait\",\"onSuccess\":\"STOP\"}")));
    }

    @Test
    void modelMistakesExplainTheirFix() {
        var listArgument = assertThrows(IllegalArgumentException.class, () -> BehaviorMachine.parse(
            "{\"id\":\"w\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"move_to\",\"arguments\":{\"position\":[1,64,2]},\"onSuccess\":\"STOP\"}}}"));
        assertTrue(listArgument.getMessage().contains("argument 'position'"), listArgument.getMessage());
        // Numbers are accepted as text.
        BehaviorMachine.parse("{\"id\":\"w\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"move_to\",\"arguments\":{\"x\":1,\"y\":64,\"z\":2},\"onSuccess\":\"STOP\"}}}");
        var duplicate = assertThrows(IllegalArgumentException.class, () -> com.swishhyy.artificialsovereignty.behavior.Blueprint.validate(
            new com.swishhyy.artificialsovereignty.behavior.Blueprint("hut", java.util.List.of(
                new com.swishhyy.artificialsovereignty.behavior.Blueprint.Placement(0, 0, 0, "oak_planks"),
                new com.swishhyy.artificialsovereignty.behavior.Blueprint.Placement(0, 0, 0, "oak_planks")))));
        assertTrue(duplicate.getMessage().contains("block 1 repeats position 0,0,0"), duplicate.getMessage());
    }
}
