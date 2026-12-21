package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.military.DefendField;
import com.swishhyy.artificialsovereignty.planning.Plan;
import com.swishhyy.artificialsovereignty.planning.PlanField;
import com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class PlanAndDefendTest {
    private static PlanField.Order order(String json) {
        return PlanField.order(JsonParser.parseString(json));
    }

    @Test void aPlanIsSetThenItsStepsAreMarkedDoneAcrossReviews() {
        Plan plan = PlanField.apply(null, order("{\"goal\":\"bolster defences\",\"steps\":[\"wall\",\"two guards\",\"iron gear\"]}"), 3);
        assertEquals(3, plan.steps.size());
        assertTrue(plan.render().contains("[ ] 1. wall  <- next"));
        plan = PlanField.apply(plan, order("{\"done\":[1]}"), 4);
        assertTrue(plan.render().contains("[x] 1. wall"));
        assertTrue(plan.render().contains("[ ] 2. two guards  <- next"));
        assertEquals(3, plan.setDay, "marking progress keeps the plan");
        plan = PlanField.apply(plan, order("{\"done\":[2,3]}"), 5);
        assertTrue(plan.render().contains("Every step is done"));
        assertNull(PlanField.apply(plan, order("{\"clear\":true}"), 6));
    }

    @Test void badPlansAreRejectedWithAReason() {
        assertThrows(IllegalArgumentException.class, () -> order("{\"steps\":[\"a\"]}"));
        assertThrows(IllegalArgumentException.class, () -> order("{\"goal\":\"g\",\"steps\":[]}"));
        assertThrows(IllegalArgumentException.class, () -> order("{\"done\":[9]}"));
        assertThrows(IllegalArgumentException.class, () -> order("{\"goal\":\"g\",\"steps\":[\"1\",\"2\",\"3\",\"4\",\"5\",\"6\",\"7\",\"8\",\"9\"]}"));
    }

    @Test void wordyStepsAndLessonsAreShortenedNotRejected() {
        String wordy = "Gather enough iron ore from the caves to the east and smelt it ".repeat(4);
        var order = PlanField.order(JsonParser.parseString("{\"goal\":\"arm\",\"steps\":[\"" + wordy + "\"]}"));
        String step = PlanField.apply(null, order, 1).steps.getFirst();
        assertTrue(step.length() <= PlanField.MAX_TEXT && step.endsWith("\u2026") && step.startsWith("Gather enough iron"), step);
        String lesson = com.swishhyy.artificialsovereignty.planning.LessonsField.lessons(JsonParser.parseString("[\"" + wordy + "\"]")).getFirst();
        assertTrue(lesson.length() <= PlanField.MAX_TEXT, lesson);
    }

    @Test void defendListsMobTypesButNeverPlayers() {
        assertEquals(Set.of("zombie", "spider"), DefendField.types(JsonParser.parseString("[\"zombie\",\"minecraft:spider\"]")));
        assertTrue(DefendField.types(JsonParser.parseString("[]")).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> DefendField.types(JsonParser.parseString("[\"player\"]")));
        assertThrows(IllegalArgumentException.class, () -> DefendField.types(JsonParser.parseString("[\"Zombie Boss\"]")));
    }

    @Test void lessonsAreKeptWithoutRepeatsAndCapped() {
        var kept = new java.util.ArrayList<String>();
        com.swishhyy.artificialsovereignty.planning.LessonsField.keep(kept,
            com.swishhyy.artificialsovereignty.planning.LessonsField.lessons(JsonParser.parseString("[\"a\",\"b\"]")));
        com.swishhyy.artificialsovereignty.planning.LessonsField.keep(kept, java.util.List.of("a"));
        assertEquals(java.util.List.of("b", "a"), kept, "a repeated lesson moves to the end");
        for (int i = 0; i < 40; i++) com.swishhyy.artificialsovereignty.planning.LessonsField.keep(kept, java.util.List.of("l" + i));
        assertEquals(30, kept.size());
        assertEquals("l39", kept.getLast());
        assertThrows(IllegalArgumentException.class, () -> com.swishhyy.artificialsovereignty.planning.LessonsField.lessons(JsonParser.parseString("[]")));
    }

    @Test void kingsLeaveLabourToCitizens() {
        var guard = new BehaviorMachine("guard", "a", Map.of("a", new BehaviorMachine.State("guard", Map.of(), "a", "a")), null, null, null, null);
        var chop = new BehaviorMachine("chop", "a", Map.of("a", new BehaviorMachine.State("fell_tree", Map.of(), "a", "a")), null, null, null, null);
        assertNull(StarterRoutine.labour(guard));
        assertEquals("fell_tree", StarterRoutine.labour(chop));
    }
}
