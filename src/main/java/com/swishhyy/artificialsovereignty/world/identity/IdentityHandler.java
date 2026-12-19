package com.swishhyy.artificialsovereignty.world.identity;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.identity.KingdomIdentity;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;

/** Replaces the kingdom's identity. Name tags and client appearance follow within {@link AppearanceSync#REFRESH_TICKS}. */
public final class IdentityHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomIdentity identity = KingdomIdentity.parse(value);
        return () -> {
            context.kingdom().identity = identity;
            context.events().append(context.kingId(), "identity", "Adopted identity " + identity.summary());
        };
    }
}
