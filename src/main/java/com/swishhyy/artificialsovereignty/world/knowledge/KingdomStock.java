package com.swishhyy.artificialsovereignty.world.knowledge;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.crafting.RegistryIds;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Map;
import java.util.TreeMap;

/** Items the kingdom legitimately knows it has: the King's carried stacks and the last storage counts. */
final class KingdomStock {
    private KingdomStock() {}

    /** Full item IDs to counts; an unloaded King contributes nothing rather than a guess. */
    static Map<String, Integer> of(KingdomState kingdom, Citizen king) {
        Map<String, Integer> stock = new TreeMap<>();
        if (king != null && king.isAlive()) {
            var inventory = king.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                var stack = inventory.getItem(slot);
                if (!stack.isEmpty()) stock.merge(RegistryIds.of(stack.getItem()), stack.getCount(), Integer::sum);
            }
        }
        var construction = kingdom.construction;
        if (construction != null) construction.storage().sites.values().forEach(site -> {
            // Storage counts are keyed without the minecraft: namespace.
            if (!site.destroyed) site.counts.forEach((item, count) ->
                stock.merge(item.contains(":") ? item : "minecraft:" + item, count, Integer::sum));
        });
        return stock;
    }
}
