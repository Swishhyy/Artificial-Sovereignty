package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;

/** Observation section: the personal names the King has given, so it can keep its own naming consistent. */
public final class CitizenNamesObservation {
    private static final int SHORT_UUID = 8;

    private CitizenNamesObservation() {}

    public static String render(ObservationContext context) {
        StringBuilder text = new StringBuilder();
        for (CitizenState citizen : context.kingdom().workers)
            if (citizen.givenName != null)
                text.append(citizen.uuid, 0, Math.min(SHORT_UUID, citizen.uuid.length())).append(' ').append(citizen.givenName).append("; ");
        return text.isEmpty() ? null : text.toString().strip();
    }
}
