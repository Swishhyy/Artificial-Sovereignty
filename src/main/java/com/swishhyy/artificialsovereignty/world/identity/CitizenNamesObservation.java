package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.identity.PersonalNames;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;

/**
 * Observation section: the King's own name and every citizen's personal name (UUID prefix, name, and
 * "default" when the King has not chosen one), so it can keep its naming consistent.
 */
public final class CitizenNamesObservation {
    private static final int SHORT_UUID = 8;

    private CitizenNamesObservation() {}

    public static String render(ObservationContext context) {
        KingdomState kingdom = context.kingdom();
        StringBuilder text = new StringBuilder();
        if (kingdom.kingUuid != null)
            text.append("you: ").append(KingNames.of(kingdom)).append(given(kingdom.kingBehavior) ? "" : " (default)").append("; ");
        for (CitizenState citizen : kingdom.workers)
            text.append(citizen.uuid, 0, Math.min(SHORT_UUID, citizen.uuid.length())).append(' ')
                .append(PersonalNames.of(citizen.uuid, citizen.givenName)).append(given(citizen) ? "" : " (default)").append("; ");
        return text.isEmpty() ? null : text.toString().strip();
    }

    private static boolean given(CitizenState citizen) {
        return citizen != null && citizen.givenName != null;
    }
}
