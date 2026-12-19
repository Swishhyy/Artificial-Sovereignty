package com.swishhyy.artificialsovereignty.world.identity;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.identity.CitizenNamesField;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Gives or clears citizens' personal names. Name tags follow within {@link AppearanceSync#REFRESH_TICKS}. */
public final class CitizenNamesHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        var names = CitizenNamesField.parse(value);
        // Like titles, names for citizens who are gone (or never were) are skipped rather than failing the decision.
        List<CitizenState> changed = new ArrayList<>();
        for (CitizenState citizen : context.kingdom().workers)
            if (names.containsKey(citizen.uuid) && !Objects.equals(names.get(citizen.uuid), citizen.givenName)) changed.add(citizen);
        if (changed.isEmpty()) return () -> { };
        return () -> {
            StringBuilder summary = new StringBuilder("Named citizens");
            for (CitizenState citizen : changed) {
                citizen.givenName = names.get(citizen.uuid);
                summary.append(' ').append(citizen.uuid, 0, Math.min(8, citizen.uuid.length())).append('=').append(citizen.givenName);
            }
            context.events().append(context.kingId(), "identity", summary.toString());
        };
    }
}
