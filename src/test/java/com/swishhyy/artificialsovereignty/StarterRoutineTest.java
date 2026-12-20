package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.library.StarterLibrary;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.behavior.StarterRoutine;
import com.swishhyy.artificialsovereignty.world.library.LibraryJobs;
import java.util.ArrayList;
import java.util.List;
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

    @Test
    void naming_a_library_job_copies_it_in_once() {
        StarterLibrary.install(Path.of("src/main/resources"));
        var kingdom = new KingdomState();
        List<String> events = new ArrayList<>();
        assertTrue(LibraryJobs.ensure(kingdom, "farmer", (category, text) -> events.add(category)));
        assertTrue(kingdom.templates.containsKey("farmer"));
        assertTrue(LibraryJobs.ensure(kingdom, "farmer", (category, text) -> events.add(category)));
        assertEquals(List.of("adopted"), events, "the second use finds the kingdom's own copy");
        assertFalse(LibraryJobs.ensure(kingdom, "no_such_job", (category, text) -> events.add(category)));
        assertNull(LibraryJobs.find(kingdom, "no_such_job"));
    }

    @Test
    void aJobThatOnlyFailsHandsTheBodyBackToTheRoutine() {
        StarterLibrary.install(Path.of("src/main/resources"));
        var kingdom = new KingdomState();
        var citizen = new CitizenState();
        citizen.assign("farmer");
        citizen.failStreak = StarterRoutine.STALLED_FAILURES - 1;
        assertNull(StarterRoutine.rescueStalled(kingdom, citizen), "a short streak is left to the job");
        citizen.failStreak++;
        assertEquals("farmer", StarterRoutine.rescueStalled(kingdom, citizen));
        assertEquals(StarterRoutine.JOB, citizen.template);
        assertEquals(0, citizen.failStreak);
        citizen.failStreak = 99;
        assertNull(StarterRoutine.rescueStalled(kingdom, citizen), "the routine itself is never replaced");
    }
}
