package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class HeldSpeechTest {
    @Test void aPlayersNewerMessageReplacesTheirWaitingOneAndTheQueueStaysBounded() {
        KingdomState state = new KingdomState();
        UUID alex = UUID.randomUUID();
        state.holdSpeech(alex, "first");
        state.holdSpeech(UUID.randomUUID(), "other");
        state.holdSpeech(alex, "second");
        assertEquals(2, state.heldSpeech().size());
        assertEquals("other", state.heldSpeech().peekFirst().reason());
        assertEquals("second", state.heldSpeech().peekLast().reason());
        for (int i = 0; i < 20; i++) state.holdSpeech(UUID.randomUUID(), "m" + i);
        assertEquals(KingdomState.MAX_HELD_SPEECH, state.heldSpeech().size());
        assertEquals("m19", state.heldSpeech().peekLast().reason());
    }
}
