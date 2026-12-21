package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.map.ClaimShape;
import com.swishhyy.artificialsovereignty.map.KingMarker;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClaimShapeTest {
    private static final ClaimShape CLAIM = new ClaimShape("king_2", "Hearthstead", 0xC03030, "minecraft:overworld", 100, -40, 32);

    @Test void chunksAreClaimedByTheirCentreInTheClaimsDimension() {
        assertTrue(CLAIM.coversChunk("minecraft:overworld", 100 >> 4, -40 >> 4));
        assertTrue(CLAIM.coversChunk("minecraft:overworld", (100 + 24) >> 4, -40 >> 4));
        assertFalse(CLAIM.coversChunk("minecraft:overworld", (100 + 48) >> 4, -40 >> 4));
        assertFalse(CLAIM.coversChunk("minecraft:the_nether", 100 >> 4, -40 >> 4));
    }

    @Test void regionsTouchingTheClaimAreFound() {
        assertTrue(CLAIM.touchesRegion("minecraft:overworld", 0, -1));
        assertFalse(CLAIM.touchesRegion("minecraft:overworld", 2, 2));
        assertFalse(CLAIM.touchesRegion("minecraft:the_end", 0, -1));
    }

    @Test void claimsSurviveTheTripAndBadPacketsMeanNoClaims() {
        assertEquals(List.of(CLAIM), ClaimShape.decode(ClaimShape.encode(List.of(CLAIM))));
        assertEquals(List.of(), ClaimShape.decode("not json"));
        assertEquals(List.of(), ClaimShape.decode("[{\"name\":\"no id\"}]"));
    }

    @Test void kingMarkersSurviveTheTripAndBadPacketsMeanNone() {
        KingMarker king = new KingMarker("king_2", "King Aldric of Hearthstead", 0xC03030, "minecraft:overworld", 10, KingMarker.UNKNOWN_Y, -5);
        assertEquals(List.of(king), KingMarker.decode(KingMarker.encode(List.of(king))));
        assertEquals(List.of(), KingMarker.decode("{"));
    }
}
