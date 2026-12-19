package com.swishhyy.artificialsovereignty.knowledge;

import java.util.Map;
import java.util.TreeMap;

/**
 * Kingdom-wide count of tools, weapons and armor, split into what loaded citizens carry or wear and
 * what storage last held. Classification is by item ID so carried and stored items agree; modded gear
 * following vanilla naming is included. Minecraft-free.
 */
public final class EquipmentCensus {
    private static final String[] SUFFIXES = {"_pickaxe", "_axe", "_shovel", "_hoe", "shears", "fishing_rod", "flint_and_steel",
        "brush", "_sword", "bow", "trident", "mace", "_spear", "arrow", "_helmet", "_chestplate", "_leggings", "_boots", "shield"};

    private final Map<String, Integer> carried = new TreeMap<>();
    private final Map<String, Integer> stored = new TreeMap<>();
    private int unloaded;

    /** Tools, weapons and armor (including bows, crossbows, arrows and shields). */
    public static boolean isEquipment(String itemId) {
        for (String suffix : SUFFIXES) if (itemId.endsWith(suffix)) return true;
        return false;
    }

    public void carried(String itemId, int count) {
        if (isEquipment(itemId)) carried.merge(KnowledgeQuery.shortId(itemId), count, Integer::sum);
    }

    public void stored(String itemId, int count) {
        if (isEquipment(itemId)) stored.merge(KnowledgeQuery.shortId(itemId), count, Integer::sum);
    }

    public void unloadedCitizen() {
        unloaded++;
    }

    /** Empty when nothing is known; unloaded citizens are reported as unknown, never as unequipped. */
    public String render() {
        StringBuilder text = new StringBuilder();
        if (!carried.isEmpty()) text.append("carried or worn by loaded citizens ").append(carried);
        if (!stored.isEmpty()) text.append(text.isEmpty() ? "" : "; ").append("in storage (last count) ").append(stored);
        if (unloaded > 0 && !text.isEmpty()) text.append("; ").append(unloaded).append(" citizens not loaded (unknown)");
        return text.toString();
    }
}
