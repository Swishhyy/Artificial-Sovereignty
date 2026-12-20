package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.memory.EventJournal;
import com.swishhyy.artificialsovereignty.world.admin.DebugReport;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DebugReportTest {
    @Test
    void timelineCountsCategoriesAndListsEventsInOrder() {
        var tail = new EventJournal.Tail(List.of(
            new EventJournal.Event("t1", "k", 0L, "spawn", "King entered"),
            new EventJournal.Event("t2", "k", 1L, "decision_rejected", "bad field"),
            new EventJournal.Event("t3", "k", null, "decision_rejected", "bad state")), 1, true);
        String text = DebugReport.timeline("k", tail);
        assertTrue(text.contains("Counts: {decision_rejected=2, spawn=1}"), text);
        assertTrue(text.contains("older events omitted") && text.contains("1 unreadable lines"), text);
        assertTrue(text.indexOf("King entered") < text.indexOf("bad state") && text.contains("day ? decision_rejected: bad state"), text);
    }
}
