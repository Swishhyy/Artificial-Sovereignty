package com.swishhyy.artificialsovereignty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.memory.Standings;
import org.junit.jupiter.api.Test;

class MemoryStandingsTest {
    private static java.util.List<Standings.Change> parse(String json) {
        return Standings.parse(JsonParser.parseString(json));
    }

    @Test void kingRecordsEnemiesDebtsAndForgetsOnRequest() {
        Standings standings = new Standings();
        var change = parse("{\"Dylan\":{\"status\":\"Enemy\",\"note\":\"stole diamonds\",\"owesUs\":{\"minecraft:diamond\":4}}}").getFirst();
        standings.apply("player:u1", "Dylan", change, 3);
        standings.apply("kingdom:k2", "k2", parse("{\"kingdom:k2\":{\"status\":\"ally\",\"weOwe\":{\"bread\":10}}}").getFirst(), 5);
        String shown = standings.render();
        assertTrue(shown.startsWith("Dylan (player): enemy since day 3; owes us {diamond=4}; stole diamonds"), shown);
        assertTrue(shown.contains("k2 (kingdom): ally since day 5; we owe {bread=10}"), shown);

        // A later change keeps what it leaves out; a new status restarts "since".
        standings.apply("player:u1", "Dylan", parse("{\"Dylan\":{\"note\":\"paid back 2\"}}").getFirst(), 9);
        assertEquals("enemy", standings.get("player:u1").status);
        assertEquals(3, standings.get("player:u1").sinceDay);
        assertEquals(4, standings.get("player:u1").owesUs.get("diamond"));

        standings.apply("player:u1", "Dylan", parse("{\"Dylan\":{\"status\":\"forget\"}}").getFirst(), 10);
        assertNull(standings.get("player:u1"));
    }

    @Test void malformedStandingsAreRejectedWithAUsefulReason() {
        assertTrue(assertThrows(IllegalArgumentException.class, () -> parse("{\"Dylan\":{\"status\":\"bestie\"}}"))
            .getMessage().contains("must be one of"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> parse("{\"Dylan\":{\"mood\":\"angry\"}}"))
            .getMessage().contains("unknown field 'mood'"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"Dylan\":{\"owesUs\":{\"diamond\":-1}}}"));
        assertThrows(IllegalArgumentException.class, () -> parse("[]"));
    }
}
