package com.swishhyy.artificialsovereignty.world.settlement;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;

/**
 * Applies "settle": records the chosen site. The claim itself is founded by {@link KingFounding} on the
 * King's next loaded pass, where standing ground and the King's distance to the site are checked.
 */
public final class SettleHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        SettleField.Site site = SettleField.site(value);
        var kingdom = context.kingdom();
        // Scouting can end between the request and the reply; that is not the model's mistake, so the rest of the decision stands.
        if (!kingdom.scouting()) return () -> context.events().append(context.kingId(), "settle_ignored",
            "settle " + site.x() + "," + site.z() + " ignored: the claim is already founded at " + kingdom.centerX + "," + kingdom.centerZ);
        SettlementRecord record = kingdom.settlement;
        int radius = SettlementSettings.active().scoutRadius();
        if (!record.withinRadius(site.x(), site.z(), radius))
            throw new IllegalArgumentException("settle: " + site.x() + "," + site.z() + " is more than " + radius
                + " blocks from your spawn point " + record.originX + "," + record.originZ);
        String crowded = Separation.problem(record.originDimension, site.x(), site.z(),
            KingFounding.otherSites(context.kingId(), context.kingdoms()), SettlementSettings.active().minKingdomSeparation());
        if (crowded != null) throw new IllegalArgumentException("settle: too close to another kingdom (" + crowded + ")");
        return () -> record.order(site.x(), site.z());
    }
}
