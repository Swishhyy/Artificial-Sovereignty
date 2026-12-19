package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.TemplateLifecycle;

/** Bookkeeping when a citizen dies: the death counts against the template it was running, and its block claims end. */
public final class WorkerLoss {
    private WorkerLoss() {}

    public static void record(KingdomState kingdom, CitizenState citizen) {
        if (citizen.template != null && kingdom.templates.containsKey(citizen.template))
            TemplateLifecycle.report(kingdom, citizen.template).recordDeath();
        if (kingdom.management != null) kingdom.management.targets().release(citizen.uuid);
    }
}
