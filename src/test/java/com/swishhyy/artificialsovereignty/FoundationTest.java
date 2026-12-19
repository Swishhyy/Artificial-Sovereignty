package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.economy.PopulationEconomy;
import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class FoundationTest {
    @Test
    void defaultConfigurationIsValidAndSafe() {
        ModConfiguration config = ModConfiguration.defaults();
        assertDoesNotThrow(() -> ModConfiguration.validate(config));
        assertTrue(config.kings().stream().noneMatch(ModConfiguration.King::enabled));
        assertEquals(5, config.rules().recruitmentBread());
        assertEquals(1, config.rules().dailyUpkeepBread());
        assertEquals(5, config.rules().minimumBedLight());
    }

    @Test
    void economyReflectsBreadCostAndUpkeep() {
        assertEquals(5, PopulationEconomy.dailyBreadRequired(5, 1));
        assertEquals(5, PopulationEconomy.netDailyBread(30, 3, 5, 1));
        assertTrue(PopulationEconomy.canRecruit(5, 5, 1, 5, 64));
        assertFalse(PopulationEconomy.canRecruit(4, 5, 1, 5, 64));
        assertFalse(PopulationEconomy.canRecruit(5, 5, 0, 5, 64));
        assertThrows(IllegalArgumentException.class,
            () -> PopulationEconomy.netDailyBread(30, 0, 5, 1));
    }

    @Test
    void generatedMachineRunsWithoutAnLlmPerStep() {
        String json = """
            {
              "id":"test_behavior",
              "initialState":"find",
              "states":{
                "find":{"action":"observe","onSuccess":"move","onFailure":"STOP"},
                "move":{"action":"move_to","onSuccess":"STOP","onFailure":"find"}
              }
            }
            """;
        BehaviorInterpreter interpreter = new BehaviorInterpreter(BehaviorMachine.parse(json));
        AtomicInteger calls = new AtomicInteger();
        assertEquals(1, interpreter.tick((action, args) -> {
            calls.incrementAndGet();
            return BehaviorInterpreter.Outcome.RUNNING;
        }, 1));
        assertEquals("find", interpreter.currentState());
        assertEquals(2, interpreter.tick((action, args) -> {
            calls.incrementAndGet();
            return BehaviorInterpreter.Outcome.SUCCESS;
        }, 2));
        assertTrue(interpreter.finished());
        assertEquals(3, calls.get());
    }

    @Test
    void rejectsUnknownActionsAndBrokenStateReferences() {
        assertThrows(IllegalArgumentException.class, () -> BehaviorMachine.parse("""
            {"id":"bad","initialState":"a","states":{
              "a":{"action":"execute_shell","onSuccess":"STOP"}
            }}
            """));
        assertThrows(IllegalArgumentException.class, () -> BehaviorMachine.parse("""
            {"id":"bad","initialState":"a","states":{
              "a":{"action":"wait","onSuccess":"not_a_state"}
            }}
            """));
    }

    @Test
    void interpreterHonorsStepBudgetForCycles() {
        BehaviorMachine machine = BehaviorMachine.parse("""
            {"id":"cycle","initialState":"again","states":{
              "again":{"action":"wait","onSuccess":"again","onFailure":"STOP"}
            }}
            """);
        BehaviorInterpreter interpreter = new BehaviorInterpreter(machine);
        assertEquals(3, interpreter.tick((action, args) -> BehaviorInterpreter.Outcome.SUCCESS, 3));
        assertFalse(interpreter.finished());
    }
}
