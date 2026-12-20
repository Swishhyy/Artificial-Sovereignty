package com.swishhyy.artificialsovereignty.world.identity;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;

/** Replaces the kingdom's identity. Name tags and client appearance follow within {@link AppearanceSync#REFRESH_TICKS}. */
public final class IdentityHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomIdentity identity = KingdomIdentity.parse(value);
        KingdomIdentity current = context.kingdom().identity;
        if (identity.name == null) {
            if (current == null) throw new IllegalArgumentException("identity.name is required the first time; e.g. \"identity\":{\"name\":\"Hearthmere\"}");
            identity.name = current.name;
        }
        if (identity.primary == null) {
            String[] colors = current != null ? new String[]{current.primary, current.secondary}
                : com.swishhyy.artificialsovereignty.identity.KingdomBanner.defaultColors(context.kingId());
            identity.primary = colors[0];
            identity.secondary = colors[1];
        }
        // Kings often restate their identity; only a change is worth a history entry.
        if (current != null && current.summary().equals(identity.summary())) return () -> { };
        return () -> {
            context.kingdom().identity = identity;
            context.events().append(context.kingId(), "identity", "Adopted identity " + identity.summary());
        };
    }
}
