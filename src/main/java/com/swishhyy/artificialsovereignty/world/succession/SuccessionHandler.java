package com.swishhyy.artificialsovereignty.world.succession;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;

/** Applies the "succession" field. The heir must be a living citizen of this kingdom, never the King itself. */
public final class SuccessionHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        String heir = SuccessionField.heir(value);
        var kingdom = context.kingdom();
        if (heir != null && kingdom.workers.stream().noneMatch(worker -> heir.equals(worker.uuid)))
            throw new IllegalArgumentException("succession heir " + heir + " is not one of your citizens");
        return () -> kingdom.succession().heir = heir;
    }
}
