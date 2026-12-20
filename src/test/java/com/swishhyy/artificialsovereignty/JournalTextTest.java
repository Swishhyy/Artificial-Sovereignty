package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.world.admin.JournalText;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JournalTextTest {
    @Test
    void labelsArePlainWordsAndUnknownCategoriesAreReadable() {
        assertEquals("Rejected", JournalText.label("decision_rejected"));
        assertEquals("Treaty signed", JournalText.label("treaty_signed"));
    }

    @Test
    void briefDropsTheKingFacingListsAndLongObjects() {
        assertEquals("Behavior has unknown field 'titles'",
            JournalText.brief("Behavior has unknown field 'titles'; allowed: [initialState, states]"));
        assertEquals("Field 'kingBehavior' must be a JSON string (got an object)",
            JournalText.brief("Field 'kingBehavior' must be a JSON string, got {\"id\":\"survey\"}"));
        assertTrue(JournalText.brief("x".repeat(500)).length() <= JournalText.BRIEF_CHARS);
    }
}
