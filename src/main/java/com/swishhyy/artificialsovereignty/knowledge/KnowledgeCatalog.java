package com.swishhyy.artificialsovereignty.knowledge;

import java.util.List;
import java.util.Locale;

/** Mechanical facts independent of policy, professions, or prescribed goals. */
public final class KnowledgeCatalog {
    private KnowledgeCatalog() {}
    private record Entry(String keywords, String fact) {}
    private static final List<Entry> ENTRIES = List.of(
        new Entry("wood log planks sticks crafting", "Logs make four matching planks. Two planks make four sticks. Four planks in a 2x2 grid make a crafting table."),
        new Entry("tools stone ore pickaxe", "Pickaxes mine stone and ores. Stone needs a wooden or better pickaxe for cobblestone. Iron ore needs stone or better; diamond ore needs iron or better. Tools wear with use."),
        new Entry("iron copper furnace smelt fuel coal", "A furnace uses input, fuel and output slots. Iron ore drops raw iron; smelt raw iron into ingots. Coal, charcoal and many wood items are fuels. A furnace is eight cobblestone around an empty center."),
        new Entry("farming wheat seeds bread food water farmland hoe", "Tilling dirt or grass with a hoe creates farmland. Plant wheat seeds on farmland, let crops mature, harvest wheat and seeds, then replant. Water within four blocks hydrates farmland. Three wheat yields one bread."),
        new Entry("housing bed wool sheep light torch", "Three wool and three planks make a bed. A bed occupies two horizontal blocks. The mod requires separate beds, safe support and block light by default. A coal and stick make four torches."),
        new Entry("inventory chest storage transport", "A chest is eight planks around an empty center. Items are physically carried. Villagers must approach storage or a king to transfer items. A furnace is also a container with slot-specific rules."),
        new Entry("building placement blueprint materials", "A blueprint lists relative block positions and items; placing requires the corresponding inventory item. A clear destination and valid block support are required. Buildings do not appear instantly."),
        new Entry("combat armor weapon health hostile", "Melee requires reaching the target and line of sight. Weapon durability is finite. Server hostility settings, protected regions and diplomatic stance take precedence over orders."),
        new Entry("sleep night hunger bread upkeep recruitment", "Citizens consume bread according to configured upkeep. Unpaid days slow routine work and eventually cause starvation. Recruitment also spends bread and requires housing unless configured otherwise."),
        new Entry("dimension nether end portal", "Vanilla portals require special structures and travel rules. This runtime can operate in any loaded dimension but does not yet provide generalized portal-building or inter-dimensional navigation."),
        new Entry("diplomacy laws membership claim", "Kings maintain independent standings and written laws. Claims restrict AI edits, and concrete rules can warn/report/set hostility on entry, exit, harm, block-breaking, sprinting, blocking or holding weapons. Members may voluntarily pay bread tax."),
        new Entry("knowledge recipes modded craft grid", "Crafting grid accepts a 2x2 or 3x3 row-major list of item IDs and '-' for empty. The live recipe manager validates ordinary recipes, including compatible data packs and mods. A nearby table is required for 3x3.")
    );

    public static List<String> search(String query) {
        if (query == null || query.isBlank() || query.length() > 80) return List.of();
        String[] words = query.toLowerCase(Locale.ROOT).split("[^a-z0-9_]+");
        return ENTRIES.stream().filter(entry -> {
            for (String word : words) if (word.length() > 1 && entry.keywords.contains(word)) return true;
            return false;
        }).limit(6).map(Entry::fact).toList();
    }
}
