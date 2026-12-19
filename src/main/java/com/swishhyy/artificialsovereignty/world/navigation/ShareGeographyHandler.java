package com.swishhyy.artificialsovereignty.world.navigation;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.navigation.Feature;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.ShareGeographyField;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import com.swishhyy.artificialsovereignty.world.governance.Envoys;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Applies "share_geography": copies the King's own sightings into another standing kingdom's memory,
 * marked as reported by this King and keeping their age. Correspondence rules match treaties.
 */
public final class ShareGeographyHandler implements DecisionHandler {
    /** Same inbox bound as ordinary diplomacy; notices beyond it are dropped but the features still arrive. */
    private static final int INBOX_LIMIT = 32;

    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        ShareGeographyField.Order order = ShareGeographyField.parse(value);
        String self = context.kingId();
        if (order.king().equals(self)) throw new IllegalArgumentException("share_geography cannot target your own kingdom");
        KingdomState recipient = context.kingdoms().get(order.king());
        boolean enabled = context.config().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(order.king()));
        if (recipient == null || recipient.collapsed || !enabled)
            throw new IllegalArgumentException("share_geography: no standing kingdom " + order.king());
        if (!Envoys.canCorrespond(context.server(), context.config(), context.kingdom(), recipient))
            throw new IllegalArgumentException("Messenger mode: your King must stand beside King " + order.king() + " to share geography");
        if (context.kingdom().geography == null || context.kingdom().geography.ownSightings(order.kinds(), order.limit()).isEmpty())
            throw new IllegalArgumentException("share_geography: your citizens have seen no features of those kinds");
        return () -> {
            List<Feature> shared = GeographyMemory.of(context.kingdom()).ownSightings(order.kinds(), order.limit());
            int added = GeographyMemory.of(recipient).receive(shared, self);
            String kinds = order.kinds().stream().map(FeatureKind::label).sorted().collect(Collectors.joining(","));
            String notice = "shared " + shared.size() + " geography features (" + kinds + "), " + added + " new to you";
            if (recipient.inbox.size() < INBOX_LIMIT) recipient.inbox.add(self + ": " + notice);
            context.events().append(order.king(), "diplomacy", self + " " + notice);
            context.events().append(self, "diplomacy", "Shared " + shared.size() + " geography features (" + kinds + ") with " + order.king());
        };
    }
}
