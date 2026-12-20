package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.world.settlement.GoalSettings;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GoalAndIdentityTidyTest {
    @Test
    void goalsDefaultToGrowthAndCanBeOverriddenOrClearedPerKing() {
        assertEquals(GoalSettings.DEFAULT_GOAL, GoalSettings.defaults().goalFor("king_1"));
        GoalSettings custom = new GoalSettings("Survive.", Map.of("king_2", " "));
        assertEquals("Survive.", custom.goalFor("king_1"));
        assertEquals("", custom.goalFor("king_2"));
        assertThrows(IllegalArgumentException.class, () -> new GoalSettings("x".repeat(400), null).validate());
    }

    @Test
    void badIdentityDetailsAreDroppedButNameAndColorsKept() {
        JsonObject decision = KingDecision.parse("""
            {"identity":{"name":"Rosuine","colors":{"primary":"#6b8e23","secondary":"#d9c27e"},
             "emblem":"%s","customs":["Share food"],"settlementNames":["Golden Grass"]}}""".formatted("E".repeat(40)));
        JsonObject identity = decision.getAsJsonObject("identity");
        assertEquals("Rosuine", identity.get("name").getAsString());
        assertFalse(identity.has("emblem"));
        assertFalse(identity.has("settlementNames"));
        assertTrue(identity.has("customs"));
        assertTrue(decision.get(KingDecision.IGNORED).toString().contains("identity.emblem"));
    }
}
