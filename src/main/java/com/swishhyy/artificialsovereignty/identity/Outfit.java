package com.swishhyy.artificialsovereignty.identity;

import java.util.List;
import java.util.Locale;

/**
 * Work clothing read from the title the King gives a citizen. Purely cosmetic: it never limits what a citizen
 * may do, and a citizen whose title names no trade wears plain clothes.
 */
public enum Outfit {
    PLAIN(List.of()),
    FARMER(List.of("farm", "harvest", "shepherd", "herd", "gardener", "planter", "rancher", "beekeeper")),
    SMITH(List.of("smith", "forge", "armorer", "armourer", "smelter", "metal")),
    MINER(List.of("miner", "mine", "quarr", "digger", "delver", "prospector")),
    WOODCUTTER(List.of("wood", "lumber", "forester", "logger", "carpenter", "sawyer")),
    FISHER(List.of("fish", "angler", "sailor", "boat")),
    BUILDER(List.of("build", "mason", "architect", "construct", "engineer")),
    SCHOLAR(List.of("scholar", "scribe", "librar", "clerk", "cleric", "priest", "healer", "sage", "enchant", "alchemist")),
    MERCHANT(List.of("merchant", "trader", "hauler", "courier", "porter", "carrier", "cook", "baker"));

    private final List<String> words;

    Outfit(List<String> words) {
        this.words = words;
    }

    /** First trade whose word appears in the title, else PLAIN. */
    public static Outfit of(String title) {
        if (title == null) return PLAIN;
        String lower = title.toLowerCase(Locale.ROOT);
        for (Outfit outfit : values()) for (String word : outfit.words) if (lower.contains(word)) return outfit;
        return PLAIN;
    }

    /** Null for ordinals outside the enum, so malformed network data is ignored rather than trusted. */
    public static Outfit byOrdinal(int ordinal) {
        Outfit[] outfits = values();
        return ordinal >= 0 && ordinal < outfits.length ? outfits[ordinal] : null;
    }
}
