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
        new Entry("dimension nether end portal obsidian frame", "A nether portal is an obsidian frame around an empty opening 2 to 21 blocks wide and 3 to 21 tall (the smallest needs 10 obsidian, corners optional), lit with flint and steel or fire (primitive light_portal); entering it (use_portal) carries the citizen to the nether, where one block equals eight overworld blocks. End portals exist only in strongholds and need twelve eyes of ender. Query dimension:ID for live facts."),
        new Entry("weather rain thunder snow storm lightning", "Weather is clear, rain or thunder. Rain falls only in biomes with precipitation and turns to snow where the biome is cold; it fills cauldrons, puts out exposed fires and keeps farmland under open sky moist. Thunderstorms darken the sky enough for hostile mobs to spawn in daylight, and lightning can start fires. Query biome:ID for temperature and precipitation."),
        new Entry("day night time sleep dark monsters", "A full day lasts 20 minutes (24000 ticks): about 10 minutes of day, then dusk, about 7 minutes of night and dawn. Hostile mobs spawn on blocks at light level 0; zombies and skeletons burn in direct sunlight. Sleeping in a bed is only possible at night or during thunder and sets the spawn point."),
        new Entry("transport rail minecart boat horse ride travel", "Rails carry minecarts; powered rails need a redstone signal to accelerate. Boats are fast on water and ice and carry two passengers. Horses, donkeys and mules must be tamed by repeated mounting and need a saddle to steer; donkeys and mules carry a chest. Walking speed is about 4.3 blocks per second, sprinting 5.6."),
        new Entry("redstone signal power lever button repeater piston", "Redstone dust carries a signal up to 15 blocks, losing one strength per block. Levers, buttons, pressure plates, daylight detectors and redstone torches are power sources. Repeaters restore strength and add delay; comparators compare or measure containers. Pistons push up to 12 blocks; sticky pistons also pull. Doors, trapdoors, lamps, rails and hoppers react to power."),
        new Entry("enchanting enchant lapis bookshelf experience levels anvil grindstone", "An enchanting table offers three enchantments costing 1 to 3 lapis lazuli and that many levels, with level requirements up to 30 when 15 bookshelves surround it one block away. An anvil repairs, combines and renames for levels and can break. A grindstone removes non-curse enchantments and returns some experience. Query enchantment:ID for live facts."),
        new Entry("brewing potion brew blaze nether wart bottle", "A brewing stand burns blaze powder (20 brews each) and brews up to three bottles with one ingredient. Water bottles plus nether wart make awkward potions, the base for most effects; redstone lengthens, glowstone strengthens, fermented spider eye corrupts and gunpowder makes splash potions. Query brewing:ITEM or brewing:POTION for live recipes."),
        new Entry("animal breed breeding cow sheep pig chicken shear milk wool", "Two adults of a species fed their breeding food produce a baby that grows up in about 20 minutes; each adult then waits 5 minutes before breeding again. Sheep are sheared for wool and regrow it by eating grass; cows and mooshrooms fill an empty bucket with milk. Query animal:ID for health and breeding food."),
        new Entry("mob monster hostile neutral creeper zombie skeleton spider", "Hostile mobs attack on sight: zombies and skeletons burn in sunlight, creepers explode, spiders are neutral in bright light. Neutral mobs such as endermen, wolves, bees and iron golems attack only when provoked. Query mob:ID for live health, attack and speed."),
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
