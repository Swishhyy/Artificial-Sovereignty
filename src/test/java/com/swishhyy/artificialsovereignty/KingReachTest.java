package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.world.loading.LastSeen;
import com.swishhyy.artificialsovereignty.world.loading.LoadingSettings;
import com.swishhyy.artificialsovereignty.world.players.KingWhisper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** /msg to Kings and which bodies keep their own chunks loaded. */
class KingReachTest {
    @Test void whispersParseLikeVanillaMsg() {
        assertEquals(new KingWhisper("king_2", "attack king_3 now"), KingWhisper.parse("msg king_2 attack king_3 now"));
        assertEquals(new KingWhisper("Aldric", "hi"), KingWhisper.parse("/W   Aldric  hi"));
        assertEquals(new KingWhisper("Aldric", "hi"), KingWhisper.parse("tell Aldric hi"));
        assertNull(KingWhisper.parse("msg king_2"), "no text");
        assertNull(KingWhisper.parse("say king_2 hi"), "other commands");
        assertNull(KingWhisper.parse("msg king_2 " + "x".repeat(KingWhisper.MAX_TEXT + 1)));
        assertNull(KingWhisper.parse(null));
    }

    @Test void straysAreFarFromClaimAndKing() {
        LastSeen king = new LastSeen("minecraft:overworld", 100, 100);
        assertFalse(king.farFrom("minecraft:overworld", 110, 90, 1), "same chunk");
        assertFalse(king.farFrom("minecraft:overworld", 120, 100, 1), "next chunk is within 1");
        assertTrue(king.farFrom("minecraft:overworld", 140, 100, 1), "two chunks away");
        assertTrue(king.farFrom("minecraft:the_nether", 100, 100, 8), "other dimension");
    }

    @Test void strayLoadersAreCapped() {
        assertEquals(8, LoadingSettings.defaults().strayLoaders());
        assertDoesNotThrow(() -> new LoadingSettings(2, 1, 0).validate());
        assertThrows(IllegalArgumentException.class, () -> new LoadingSettings(2, 1, 65).validate());
    }
}
