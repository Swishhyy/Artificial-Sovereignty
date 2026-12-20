package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.governance.RetaliationLog;
import com.swishhyy.artificialsovereignty.governance.RetaliationSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RetaliationTest {
    @Test
    void theDailyCountResetsEachDayAndSightingsExpire() {
        var log = new RetaliationLog();
        log.record("p1", 4);
        assertEquals(1, log.count("p1", 4));
        assertEquals(0, log.count("p1", 5), "a new day starts fresh");
        log.record("p1", 5);
        assertEquals(1, log.count("p1", 5));
        log.saw("p1", "Steve", 10, 64, 20, "minecraft:overworld", 1_000);
        assertEquals(10, log.fresh("p1", 1_000 + RetaliationLog.SIGHTING_TICKS).x);
        assertNull(log.fresh("p1", 1_001 + RetaliationLog.SIGHTING_TICKS), "old sightings are not followed");
        for (int i = 0; i < RetaliationLog.MAX_SIGHTINGS + 5; i++) log.saw("q" + i, "q", 0, 0, 0, "d", 2_000);
        assertEquals(RetaliationLog.MAX_SIGHTINGS, log.sightings.size());
    }

    @Test
    void settingsDefaultOnWithOnePerDayAndValidate() {
        var defaults = RetaliationSettings.defaults();
        assertTrue(defaults.allows("entomb") && defaults.allows("harm_pet") && defaults.allows("hunt_player") && defaults.allows("seize_from_container"));
        assertFalse(defaults.allows("attack"), "only the four retaliation actions are switched here");
        assertEquals(1, defaults.maxPerPlayerPerDay());
        assertFalse(new RetaliationSettings(true, true, false, true, 1, 60).allows("harm_pet"));
        assertThrows(IllegalArgumentException.class, () -> new RetaliationSettings(null, null, null, null, 99, null).validate());
    }
}
