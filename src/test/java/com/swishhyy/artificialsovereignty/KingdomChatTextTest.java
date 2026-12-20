package com.swishhyy.artificialsovereignty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.swishhyy.artificialsovereignty.chat.ChatText;
import com.swishhyy.artificialsovereignty.chat.MessageTone;
import com.swishhyy.artificialsovereignty.chat.RepeatGate;
import org.junit.jupiter.api.Test;

class KingdomChatTextTest {
    @Test
    void compactKeepsOneBoundedLine() {
        assertEquals("We build a wall.", ChatText.compact("  We build\n a   wall. ", 20));
        String cut = ChatText.compact("a".repeat(30), 10);
        assertEquals(10, cut.length());
        assertTrue(cut.endsWith("..."));
        assertTrue(ChatText.isCut("a".repeat(30), 10));
        assertFalse(ChatText.isCut("short\n\ntext", 10));
        assertEquals("", ChatText.compact(null, 10));
    }

    @Test
    void kingColorIsStableAndNeverAWarningColor() {
        assertEquals(ChatText.kingColor("north"), ChatText.kingColor("north"));
        for (String id : new String[] {"north", "south", "king_1", "king_2", "a", ""}) {
            int color = ChatText.kingColor(id);
            assertTrue(color != MessageTone.ERROR.rgb() && color != MessageTone.WARNING.rgb() && color != MessageTone.ROUTINE.rgb());
        }
    }

    @Test
    void tonesFollowCategoryThenImportance() {
        assertEquals(MessageTone.ERROR, MessageTone.of("decision_rejected", "routine"));
        assertEquals(MessageTone.ERROR, MessageTone.of("llm_error", "routine"));
        assertEquals(MessageTone.ERROR, MessageTone.of("decision_rolled_back", "notable"));
        assertEquals(MessageTone.ERROR, MessageTone.of("king_death", "critical"));
        assertEquals(MessageTone.WARNING, MessageTone.of("provider_budget_exhausted", "notable"));
        assertEquals(MessageTone.WARNING, MessageTone.of("war", "critical"));
        assertEquals(MessageTone.SPEECH, MessageTone.of("king_message", "routine"));
        assertEquals(MessageTone.NOTABLE, MessageTone.of("recruitment", "notable"));
        assertEquals(MessageTone.ROUTINE, MessageTone.of("decision", "routine"));
        assertEquals(MessageTone.ROUTINE, MessageTone.of(null, null));
    }

    @Test
    void repeatGateHoldsBackTheSameLineFromTheSameKing() {
        var gate = new RepeatGate(100);
        assertTrue(gate.allow("north", "Hello", 0));
        assertFalse(gate.allow("north", "Hello", 99));
        assertTrue(gate.allow("south", "Hello", 99));
        assertTrue(gate.allow("north", "Goodbye", 99));
        assertTrue(gate.allow("north", "Hello", 150));
        assertFalse(gate.allow("north", "Hello", 160));
        assertTrue(gate.allow("north", "Hello", 300));
    }
}
