package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.management.Emergency;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;

/**
 * Emergency overrides: members of a department in emergency (its own, declared by an officer, or the kingdom's)
 * switch to the department's emergencyTemplate; their previous assignment is restored when it ends, unless the
 * King or an officer reassigned them in the meantime. Departments without an emergencyTemplate keep working.
 */
public final class EmergencyCoordinator {
    private EmergencyCoordinator() {}

    /** Preempts or restores members; returns how many citizens changed assignment. */
    public static int apply(KingdomState kingdom) {
        Management board = kingdom.management;
        if (board == null) return 0;
        int changed = 0;
        for (CitizenState worker : kingdom.workers) {
            String name = board.departmentOf(worker.uuid);
            Department department = name == null ? null : board.departments.get(name);
            String override = department != null && department.emergencyTemplate != null && board.inEmergency(department)
                && kingdom.templates.containsKey(department.emergencyTemplate) ? department.emergencyTemplate : null;
            if (override != null && worker.preemptedTemplate == null && !override.equals(worker.template)) {
                var previousArguments = worker.arguments;
                String previous = worker.template == null ? "" : worker.template;
                worker.assign(override);
                worker.preemptedTemplate = previous;
                worker.preemptedArguments = previousArguments;
                changed++;
            } else if (override == null && worker.preemptedTemplate != null) {
                boolean stillOnOverride = department == null || department.emergencyTemplate == null
                    || department.emergencyTemplate.equals(worker.template);
                if (stillOnOverride) {
                    String previous = worker.preemptedTemplate;
                    worker.assign(previous.isEmpty() || !kingdom.templates.containsKey(previous) ? null : previous, worker.preemptedArguments);
                    changed++;
                }
                worker.preemptedTemplate = null;
                worker.preemptedArguments = null;
            }
        }
        return changed;
    }

    /**
     * A citizen of the kingdom was hurt by an attacker inside the claim. With the King's automatic trigger on,
     * this starts (or keeps alive) an automatic emergency. Returns an event text when one starts, else null.
     */
    public static String citizenAttacked(KingdomState kingdom, String attacker, long tick, long day) {
        Management board = kingdom.management;
        if (board == null || board.emergency == null || !board.emergency.auto) return null;
        Emergency emergency = board.emergency;
        emergency.lastIncidentTick = tick;
        if (emergency.active) return null;
        emergency.start("citizen attacked in the claim by " + attacker, true, day);
        return "Automatic emergency: " + emergency.reason;
    }

    /** Ends an automatic emergency after a quiet spell; returns an event text when it ends, else null. */
    public static String expire(KingdomState kingdom, long tick) {
        Management board = kingdom.management;
        if (board == null || board.emergency == null || !board.emergency.expired(tick)) return null;
        board.emergency.end();
        return "Automatic emergency ended after " + Emergency.AUTO_CLEAR_TICKS + " ticks without attacks";
    }
}
