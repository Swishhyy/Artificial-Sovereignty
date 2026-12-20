package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.identity.PersonalNames;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.AssignHandler;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The shorthand Kings actually write when giving orders. */
class KingOrdersTest {
    @Test
    void assignKeysMayBeNamesAllOrTheKing() {
        var kingdom = new KingdomState();
        var first = new CitizenState();
        first.uuid = "11111111-1111-1111-1111-111111111111";
        var second = new CitizenState();
        second.uuid = "22222222-2222-2222-2222-222222222222";
        first.givenName = "Rosoard";
        second.givenName = "Halrimir";
        kingdom.workers.add(first);
        kingdom.workers.add(second);
        String name = PersonalNames.of(first.uuid, first.givenName);

        assertEquals(java.util.List.of(first), AssignHandler.citizens(kingdom, name.toLowerCase(java.util.Locale.ROOT)));
        assertEquals(java.util.List.of(second), AssignHandler.citizens(kingdom, second.uuid));
        assertEquals(java.util.List.of(first, second), AssignHandler.citizens(kingdom, "All"));
        assertTrue(AssignHandler.citizens(kingdom, "farmer").isEmpty(), "a job name names nobody");
    }

    @Test
    void findBlockAcceptsABlockTag() {
        assertDoesNotThrow(() -> BehaviorMachine.parse(
            "{\"id\":\"wood\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"find_block\",\"arguments\":{\"block\":\"#logs\"}}}}"));
        assertThrows(IllegalArgumentException.class, () -> BehaviorMachine.parse(
            "{\"id\":\"wood\",\"initialState\":\"a\",\"states\":{\"a\":{\"action\":\"find_block\",\"arguments\":{\"block\":\"#Bad Tag\"}}}}"));
    }
}
