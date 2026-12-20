package com.swishhyy.artificialsovereignty.world.integrity;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.HashSet;
import java.util.Set;

/**
 * After a reload, keeps the saved storage holds and build-position leases of citizens who are still on
 * the roster, so a hauler or builder that was mid-walk resumes with its claim, and drops the rest.
 * Items a worker already carries need no reconciling: haul and build_project count carried items first.
 */
public final class ReservationReconciler {
    private ReservationReconciler() {}

    /** Returns how many stale claims were dropped. */
    public static int reconcile(KingdomState kingdom) {
        var construction = kingdom.construction;
        if (construction == null) return 0;
        Set<String> holders = new HashSet<>();
        if (kingdom.kingUuid != null) holders.add(kingdom.kingUuid);
        for (CitizenState worker : kingdom.workers) holders.add(worker.uuid);
        int dropped = construction.storage().reservations().retainHolders(holders);
        for (var project : construction.projects.values()) dropped += project.reservations().retainHolders(holders);
        return dropped;
    }
}
