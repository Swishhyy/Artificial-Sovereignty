package com.swishhyy.artificialsovereignty.world.mining;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Applies the "sites" field after checking resources are real blocks and the result fits the cap. */
public final class SitesHandler implements DecisionHandler {
    @Override
    public Runnable prepare(DecisionContext context, JsonElement value) {
        KingdomState kingdom = context.kingdom();
        List<SitesField.Order> orders = SitesField.parse(value, kingdom.kingDimension, context.day());
        Set<String> names = new HashSet<>(kingdom.extraction == null ? Set.of() : kingdom.extraction.sites().keySet());
        for (SitesField.Order order : orders) {
            if (order.site() != null) {
                String resource = order.site().resource;
                if (resource != null && !BuiltInRegistries.BLOCK.containsKey(Identifier.parse(resource)))
                    throw new IllegalArgumentException("Site " + order.name() + " resource " + resource + " is not a known block");
                names.add(order.name());
            } else if (order.forget()) {
                if (!names.remove(order.name())) throw new IllegalArgumentException("Cannot forget unknown site " + order.name());
            } else if (!names.contains(order.name())) {
                throw new IllegalArgumentException("Cannot set status of unknown site " + order.name());
            }
        }
        if (names.size() > ExtractionSites.MAX_SITES)
            throw new IllegalArgumentException("At most " + ExtractionSites.MAX_SITES + " sites; forget some first");
        return () -> {
            ExtractionSites sites = ExtractionSites.of(kingdom);
            // Names are unique within one decision, so forgetting first keeps the checked cap valid.
            orders.stream().filter(SitesField.Order::forget).forEach(order -> sites.forget(order.name()));
            for (SitesField.Order order : orders) {
                if (order.site() != null) sites.define(order.name(), order.site());
                else if (order.status() != null) sites.setStatus(order.name(), order.status());
            }
        };
    }
}
