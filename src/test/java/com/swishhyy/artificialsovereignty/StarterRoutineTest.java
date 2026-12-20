package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.library.StarterLibrary;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StarterRoutineTest {
    @Test
    void idleBodiesRunTheDefaultJobButNamedJobsAreLeftAlone() {
        StarterLibrary.install(Path.of("src/main/resources"));
        var kingdom = new KingdomState();
        var idle = new CitizenState();
        assertTrue(StarterRoutine.engage(kingdom, idle, 0));
        assertEquals(StarterRoutine.JOB, idle.template);
        assertTrue(kingdom.templates.containsKey(StarterRoutine.JOB));

        var busy = new CitizenState();
        busy.assign("farmer");
        assertFalse(StarterRoutine.engage(kingdom, busy, 0));
        assertEquals("farmer", busy.template);

        busy.completed = true;
        assertFalse(StarterRoutine.engage(kingdom, busy, 100), "a stopped job stays readable for a while");
        assertFalse(StarterRoutine.engage(kingdom, busy, 100 + StarterRoutine.STOPPED_GRACE_TICKS - 1));
        assertTrue(StarterRoutine.engage(kingdom, busy, 100 + StarterRoutine.STOPPED_GRACE_TICKS), "then falls back to the routine");
        assertEquals(StarterRoutine.JOB, busy.template);
    }
}
