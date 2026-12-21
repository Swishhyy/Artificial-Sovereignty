package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.llm.RequestQueue;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RequestQueueTest {
    @Test void theLongestWaitingKingGoesNext() {
        RequestQueue queue = new RequestQueue();
        assertTrue(queue.myTurn("king_3", 0), "alone in line");
        assertFalse(queue.myTurn("king_1", 1000), "king_3 has waited longer");
        assertTrue(queue.myTurn("king_3", 2000));
        queue.served("king_3");
        assertTrue(queue.myTurn("king_1", 3000), "next in line");
    }

    @Test void aKingThatStopsAskingLosesItsPlace() {
        RequestQueue queue = new RequestQueue();
        queue.myTurn("king_3", 0);
        assertFalse(queue.myTurn("king_1", 10_000));
        assertTrue(queue.myTurn("king_1", 45_000), "king_3 last asked over 30 seconds ago");
    }
}
