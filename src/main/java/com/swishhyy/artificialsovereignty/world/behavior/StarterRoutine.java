package com.swishhyy.artificialsovereignty.world.behavior;

import com.swishhyy.artificialsovereignty.library.StarterLibrary;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;

/**
 * Keeps idle bodies busy without a model call: a King or citizen with no job (or whose job stopped) runs the library's
 * {@value #JOB} job until the King names another. Administrators change what it does by editing that library file.
 */
public final class StarterRoutine {
    public static final String JOB = "settle_in";
    /** A job that stopped stays stopped this long (one minute) before the routine takes over, so its result can be read. */
    public static final long STOPPED_GRACE_TICKS = 1200;

    private StarterRoutine() {}

    /** Puts an idle citizen on the default routine; true when it changed something. */
    public static boolean engage(KingdomState kingdom, CitizenState citizen, long tick) {
        if (citizen.template != null && !citizen.completed) {
            citizen.stoppedSeenAt = -1;
            return false;
        }
        if (citizen.template != null) {
            if (citizen.stoppedSeenAt < 0) citizen.stoppedSeenAt = tick;
            if (tick - citizen.stoppedSeenAt < STOPPED_GRACE_TICKS) return false;
        }
        citizen.stoppedSeenAt = -1;
        StarterLibrary.Job job = StarterLibrary.active().jobs().get(JOB);
        if (job == null) return false;
        if (!kingdom.templates.containsKey(JOB)) TemplateLifecycle.publish(kingdom, job.machine());
        citizen.assign(JOB);
        return true;
    }
}
