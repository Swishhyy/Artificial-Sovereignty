package com.swishhyy.artificialsovereignty.world.identity;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.identity.CitizenNamesField;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.ArrayList;
import java.util.List;

/** Gives or clears citizens' personal names. Name tags follow within {@link AppearanceSync#REFRESH_TICKS}. */
public final class CitizenNamesHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        var names = CitizenNamesField.parse(value);
        List<CitizenState> citizens = new ArrayList<>();
        for (String uuid : names.keySet()) {
            CitizenState citizen = context.kingdom().workers.stream().filter(c -> c.uuid.equals(uuid)).findFirst().orElse(null);
            if (citizen == null) throw new IllegalArgumentException("citizenNames: " + uuid + " is not one of your citizens");
            citizens.add(citizen);
        }
        return () -> {
            for (CitizenState citizen : citizens) citizen.givenName = names.get(citizen.uuid);
            context.events().append(context.kingId(), "identity", "Named citizens " + names);
        };
    }
}
