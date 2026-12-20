package com.swishhyy.artificialsovereignty.farming;

import java.util.Map;

/**
 * Upkeep worth of vanilla foods in bread units, from their hunger value (bread restores 5): 6-8 hunger is two
 * units, 3-5 one. Raw meat is worth less than cooked, so cooking pays. Foods that can poison (raw chicken, rotten
 * flesh, spider eyes, pufferfish), that leave a bowl or bottle, or that restore 2 or less are left out.
 */
public final class VanillaFoods {
    public static final Map<String, Integer> VALUES = Map.ofEntries(
        Map.entry("minecraft:cooked_beef", 2), Map.entry("minecraft:cooked_porkchop", 2), Map.entry("minecraft:pumpkin_pie", 2),
        Map.entry("minecraft:cooked_mutton", 1), Map.entry("minecraft:cooked_chicken", 1), Map.entry("minecraft:cooked_rabbit", 1),
        Map.entry("minecraft:cooked_salmon", 1), Map.entry("minecraft:cooked_cod", 1), Map.entry("minecraft:baked_potato", 1),
        Map.entry("minecraft:golden_carrot", 1), Map.entry("minecraft:apple", 1), Map.entry("minecraft:carrot", 1),
        Map.entry("minecraft:beef", 1), Map.entry("minecraft:porkchop", 1), Map.entry("minecraft:mutton", 1),
        Map.entry("minecraft:rabbit", 1));

    private VanillaFoods() {}
}
