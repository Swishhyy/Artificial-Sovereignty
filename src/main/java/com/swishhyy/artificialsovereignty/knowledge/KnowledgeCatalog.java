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
        new Entry("crops planting sugar cane cactus bamboo cocoa melon pumpkin berries mushroom nether wart kelp irrigation water", "Crops other than wheat, carrots, potatoes and beetroot are planted with place_block using the real item: sugar cane on sand, dirt or grass beside water; cactus on sand with no block beside it; bamboo on dirt, sand or gravel; cocoa beans on the side of a jungle log (facing); melon and pumpkin seeds on farmland with a free neighbouring block for the fruit; sweet berries on dirt or grass; mushrooms on most blocks at light 12 or less (any light on mycelium or podzol); nether wart on soul sand; kelp underwater. One water source hydrates farmland up to 4 blocks away on the same level, so a single water block in the middle of a 9x9 plot keeps all 80 surrounding blocks moist; use_bucket moves water."),
        new Entry("livestock animals breed lead leash fence pen eggs hunt meat leather", "Cows, sheep, pigs and chickens breed when two adults eat their food (wheat; wheat; carrots, potatoes or beetroot; seeds). Babies grow up in 20 minutes, faster when fed. Fences are 1.5 blocks tall for animals, so a fenced pen with a fence gate keeps them; a lead holds one animal and snaps beyond 12 blocks. Chickens lay an egg every 5-10 minutes. Killing an adult animal drops meat and often leather, wool or feathers."),
        new Entry("medicine healing injured potion golden apple regeneration", "Food heals citizens here by half a health point per hunger point it restores. A potion of healing restores 4 health at once (II: 8); regeneration heals over time; a golden apple gives regeneration II for 5 seconds and absorption. Potions need brewing stands, nether wart and blaze powder."),
        new Entry("housing bed wool sheep light torch", "Three wool and three planks make a bed. A bed occupies two horizontal blocks. The mod requires separate beds, safe support and block light by default. A coal and stick make four torches."),
        new Entry("inventory chest storage transport", "A chest is eight planks around an empty center. Items are physically carried. Villagers must approach storage or a king to transfer items. A furnace is also a container with slot-specific rules."),
        new Entry("building placement blueprint materials", "A blueprint lists relative block positions and items; placing requires the corresponding inventory item. A clear destination and valid block support are required. Buildings do not appear instantly."),
        new Entry("combat armor weapon health hostile", "Melee requires reaching the target and line of sight. Weapon durability is finite. Server hostility settings, protected regions and diplomatic stance take precedence over orders."),
        new Entry("sleep night hunger bread upkeep recruitment", "Citizens consume bread according to configured upkeep. Unpaid days slow routine work and eventually cause starvation. Recruitment also spends bread and requires housing unless configured otherwise."),
        new Entry("dimension nether end portal", "Vanilla portals require special structures and travel rules. This runtime can operate in any loaded dimension but does not yet provide generalized portal-building or inter-dimensional navigation."),
        new Entry("diplomacy laws membership claim", "Kings maintain independent standings and written laws. Claims restrict AI edits, and concrete rules can warn/report/set hostility on entry, exit, harm, block-breaking, sprinting, blocking or holding weapons. Members may voluntarily pay bread tax."),
        new Entry("mining tiers tool pickaxe ore obsidian diamond netherite copper", "Pickaxe tiers, lowest first: wooden and golden, then stone and copper, then iron, then diamond, then netherite. Coal and stone need any pickaxe; iron, copper and lapis ores need stone or better; gold, diamond, emerald and redstone ores need iron or better; obsidian and ancient debris need diamond or better. Query tool:BLOCK for live values."),
        new Entry("fuel smelting furnace coal charcoal lava burn", "Each furnace item smelts in 10 seconds. Fuel items smelted: coal or charcoal 8, block of coal 80, lava bucket 100 (returns the bucket), blaze rod 12, dried kelp block 20, log or planks 1.5, wooden slab 0.75, stick 0.5."),
        new Entry("smoker blast furnace smelt cook food ore", "A smoker cooks only food and a blast furnace smelts only ores, raw metals and metal gear; both work twice as fast as a furnace and burn fuel twice as fast. All three use input, fuel and output slots."),
        new Entry("food hunger eat bread meat cook", "Vanilla player hunger points restored: bread 5, baked potato 5, cooked beef or porkchop 8, cooked chicken 6, cooked mutton 6, cooked salmon 6, cooked cod 5, apple 4, carrot 3, raw potato 1, beetroot 1, golden carrot 6. Cooking raw meat restores more. Citizens of this mod eat only bread."),
        new Entry("stonecutter stone cut slab stairs brick", "A stonecutter turns one stone-type block into one recipe output, such as two slabs or one stairs, without a crafting grid. Query uses:ITEM to list what an input can become."),
        new Entry("smithing netherite upgrade template armor", "A smithing table combines a template, a base item and an addition. The netherite upgrade turns diamond gear plus one netherite ingot into netherite gear and consumes the template."),
        new Entry("armor equip helmet chestplate leggings boots protection", "Armor is worn in head, chest, legs and feet slots and reduces damage; it loses durability when its wearer is hurt."),
        new Entry("knowledge recipes modded craft grid","Crafting grid accepts a 2x2 or 3x3 row-major list of item IDs and '-' for empty. The live recipe manager validates ordinary recipes, including compatible data packs and mods. A nearby table is required for 3x3.")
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
