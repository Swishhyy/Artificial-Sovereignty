package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;

/** Observation section: the kingdom's own task board and departments. */
public final class ManagementObservation {
    public static final int MAX_CHARACTERS = 1500;

    private ManagementObservation() {}

    public static String render(ObservationContext context) {
        var kingdom = context.kingdom();
        return kingdom.management == null ? "" : kingdom.management.summary(context.day(), Roster.activity(kingdom), kingdom.templates::containsKey);
    }
}
