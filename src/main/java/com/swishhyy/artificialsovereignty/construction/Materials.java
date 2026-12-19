package com.swishhyy.artificialsovereignty.construction;

import com.swishhyy.artificialsovereignty.behavior.Blueprint;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/** Item totals a design needs: one item per placement, keyed without the minecraft: namespace. */
public final class Materials {
    private static final String DEFAULT_NAMESPACE = "minecraft:";
    private static final int MAX_SUMMARY_BLUEPRINTS = 64;

    private Materials() {}

    public static String key(String item) {
        return item.startsWith(DEFAULT_NAMESPACE) ? item.substring(DEFAULT_NAMESPACE.length()) : item;
    }

    public static Map<String, Integer> of(Collection<Blueprint.Placement> placements) {
        Map<String, Integer> totals = new TreeMap<>();
        for (Blueprint.Placement placement : placements) totals.merge(key(placement.item()), 1, Integer::sum);
        return totals;
    }

    /** "id: {item=count}" per blueprint, for the King's observation. */
    public static String summary(Map<String, Blueprint> blueprints) {
        StringBuilder text = new StringBuilder();
        blueprints.values().stream().limit(MAX_SUMMARY_BLUEPRINTS).forEach(blueprint -> {
            if (!text.isEmpty()) text.append("; ");
            text.append(blueprint.id()).append(": ").append(of(blueprint.blocks()));
        });
        return text.toString();
    }
}
