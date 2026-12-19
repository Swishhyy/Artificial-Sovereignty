package com.swishhyy.artificialsovereignty.world.knowledge;

import com.swishhyy.artificialsovereignty.knowledge.KnowledgeQuery;
import com.swishhyy.artificialsovereignty.world.crafting.RegistryIds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.BrewingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Answers block, item, food, animal, mob, biome, enchantment, brewing, structure and dimension queries
 * from the server's live registries, tags and components, so data packs and mods are reflected. Facts
 * only: nothing here reveals where anything is in the world. Read-only, server thread.
 */
public final class RegistryKnowledge {
    private static final int MAX_TAGS = 8;
    private static final int MAX_LISTED = 8;
    /** Vanilla biome temperature below which precipitation falls as snow. */
    private static final float SNOW_TEMPERATURE = 0.15f;
    /** Vanilla friction of ordinary blocks; anything else is slippery or sticky. */
    private static final float DEFAULT_FRICTION = 0.6f;

    private RegistryKnowledge() {}

    /**
     * @param origin a loaded position of the asking King, used only as loot context for sampled drops;
     *               null skips the drop sample
     */
    public static String answer(MinecraftServer server, KnowledgeQuery query, String term, ServerLevel level, BlockPos origin) {
        Identifier id = RegistryIds.id(query.subject());
        List<String> lines = switch (query.kind()) {
            case BLOCK -> block(RegistryIds.block(query.subject()), level, origin);
            case ITEM -> item(RegistryIds.item(query.subject()));
            case FOOD -> food(RegistryIds.item(query.subject()));
            case ANIMAL, MOB -> entity(id);
            case BIOME -> biome(server, id);
            case ENCHANTMENT -> enchantment(server, id);
            case BREWING -> brewing(server, id);
            case STRUCTURE -> structure(server, id);
            case DIMENSION -> dimension(server, id);
            default -> throw new IllegalArgumentException("not a registry query");
        };
        return KnowledgeQuery.answer(term, lines, "no facts recorded");
    }

    private static List<String> block(Block block, ServerLevel level, BlockPos origin) {
        var state = block.defaultBlockState();
        List<String> lines = new ArrayList<>();
        float hardness = block.defaultDestroyTime();
        lines.add(hardness < 0 ? "unbreakable" : "hardness " + hardness);
        lines.add("blast resistance " + block.getExplosionResistance());
        if (state.requiresCorrectToolForDrops()) lines.add("drops only with a correct tool (query tool:)");
        if (state.getLightEmission() > 0) lines.add("light level " + state.getLightEmission());
        if (block.getFriction() != DEFAULT_FRICTION) lines.add("friction " + block.getFriction());
        if (block.getSpeedFactor() != 1) lines.add("walking speed x" + block.getSpeedFactor());
        if (state.ignitedByLava()) lines.add("flammable");
        if (state.isRandomlyTicking()) lines.add("changes over time (random ticks: growth, spread or decay)");
        lines.add(block.asItem() == net.minecraft.world.item.Items.AIR ? "no item form" : "item " + shortId(RegistryIds.of(block.asItem())));
        if (level != null && origin != null && hardness >= 0) {
            List<ItemStack> drops = Block.getDrops(state, level, origin, null, null, ItemStack.EMPTY);
            lines.add(drops.isEmpty() ? "by hand drops nothing" : "one by-hand drop sample: " + stacks(drops));
        }
        lines.add(tags(block.builtInRegistryHolder().tags()));
        return lines;
    }

    private static List<String> item(Item item) {
        ItemStack stack = new ItemStack(item);
        List<String> lines = new ArrayList<>();
        lines.add("stacks to " + stack.getMaxStackSize());
        if (stack.isDamageableItem()) lines.add("durability " + stack.getMaxDamage());
        var food = stack.get(DataComponents.FOOD);
        if (food != null) lines.add("food " + food.nutrition() + " hunger, " + food.saturation() + " saturation");
        var tool = stack.get(DataComponents.TOOL);
        if (tool != null) lines.add("tool, base mining speed " + tool.defaultMiningSpeed() + ", wear " + tool.damagePerBlock() + " per block");
        var equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable != null) lines.add("worn in " + equippable.slot().getName() + " slot");
        if (stack.has(DataComponents.BLOCKS_ATTACKS)) lines.add("blocks attacks from the off hand (raise_shield)");
        if (stack.has(DataComponents.ENCHANTABLE)) lines.add("enchantable");
        var repairable = stack.get(DataComponents.REPAIRABLE);
        if (repairable != null) lines.add("anvil repair material " + holders(repairable.items(), BuiltInRegistries.ITEM));
        if (stack.has(DataComponents.BREWING_FUEL)) lines.add("brewing stand fuel");
        if (item instanceof BlockItem blockItem) lines.add("places block " + shortId(BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()).toString()));
        lines.add(tags(item.builtInRegistryHolder().tags()));
        return lines;
    }

    private static List<String> food(Item item) {
        var food = new ItemStack(item).get(DataComponents.FOOD);
        if (food == null) return List.of("not edible; query recipe: or uses: for what it makes");
        return List.of("restores " + food.nutrition() + " hunger and " + food.saturation() + " saturation",
            food.canAlwaysEat() ? "edible even when full" : "edible only when hungry",
            "citizens of this mod eat bread for upkeep; other food feeds players and animals");
    }

    private static List<String> entity(Identifier id) {
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(id)) throw new IllegalArgumentException("Unknown entity " + id);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(id);
        List<String> lines = new ArrayList<>();
        MobCategory category = type.getCategory();
        lines.add(switch (category) {
            case MONSTER -> "hostile monster";
            case CREATURE -> "passive animal";
            case MISC -> "not a creature (object or projectile)";
            default -> category.getName().replace('_', ' ') + " creature";
        });
        lines.add("size " + type.getWidth() + "x" + type.getHeight());
        if (type.fireImmune()) lines.add("immune to fire and lava");
        if (DefaultAttributes.hasSupplier(type)) {
            @SuppressWarnings("unchecked")
            var attributes = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
            lines.add("health " + attributes.getBaseValue(Attributes.MAX_HEALTH));
            if (attributes.hasAttribute(Attributes.ATTACK_DAMAGE)) lines.add("attack " + attributes.getBaseValue(Attributes.ATTACK_DAMAGE));
            if (attributes.hasAttribute(Attributes.ARMOR) && attributes.getBaseValue(Attributes.ARMOR) > 0)
                lines.add("armor " + attributes.getBaseValue(Attributes.ARMOR));
            lines.add("speed " + attributes.getBaseValue(Attributes.MOVEMENT_SPEED));
        }
        var breedingFood = TagKey.create(Registries.ITEM, id.withPath(id.getPath() + "_food"));
        List<String> foods = new ArrayList<>();
        BuiltInRegistries.ITEM.getTagOrEmpty(breedingFood).forEach(holder -> foods.add(shortId(RegistryIds.of(holder.value()))));
        if (!foods.isEmpty()) lines.add("breeding/taming food " + list(foods));
        return lines;
    }

    private static List<String> biome(MinecraftServer server, Identifier id) {
        var biome = reference(server, Registries.BIOME, id);
        float temperature = biome.value().getBaseTemperature();
        List<String> lines = new ArrayList<>();
        lines.add("temperature " + temperature);
        lines.add(!biome.value().hasPrecipitation() ? "no rain or snow" : temperature < SNOW_TEMPERATURE ? "snows" : "rains");
        lines.add(tags(biome.tags()));
        return lines;
    }

    private static List<String> enchantment(MinecraftServer server, Identifier id) {
        var enchantment = reference(server, Registries.ENCHANTMENT, id);
        var definition = enchantment.value().definition();
        List<String> lines = new ArrayList<>();
        lines.add(enchantment.value().description().getString());
        lines.add("max level " + definition.maxLevel());
        lines.add("table cost from " + enchantment.value().getMinCost(1) + " levels");
        lines.add("anvil cost " + definition.anvilCost() + " per level");
        lines.add("applies to " + holders(definition.supportedItems(), BuiltInRegistries.ITEM));
        if (enchantment.value().exclusiveSet().size() > 0)
            lines.add("incompatible with " + holders(enchantment.value().exclusiveSet(), null));
        if (enchantment.is(EnchantmentTags.CURSE)) lines.add("curse (survives the grindstone)");
        lines.add(enchantment.is(EnchantmentTags.IN_ENCHANTING_TABLE) ? "offered by the enchanting table" : "not offered by the enchanting table");
        return lines;
    }

    /** A potion ID lists the recipes that make or use it; an item ID lists the recipes it is the reagent of. */
    private static List<String> brewing(MinecraftServer server, Identifier id) {
        Optional<Holder.Reference<Potion>> potion = BuiltInRegistries.POTION.get(id);
        Item reagent = potion.isPresent() ? null : RegistryIds.item(id.toString());
        List<String> lines = new ArrayList<>();
        for (var holder : server.getRecipeManager().getRecipes()) {
            if (holder.value().getType() != RecipeType.BREWING) continue;
            BrewingRecipe recipe = (BrewingRecipe) holder.value();
            ItemStack output = recipe.getOutput().create();
            String input = brewingInput(recipe);
            boolean relevant = potion.map(wanted -> output.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(wanted)
                    || input.contains("(" + shortId(id.toString()) + ")"))
                .orElseGet(() -> recipe.getReagent().test(new ItemStack(reagent)));
            if (relevant) lines.add(input + " + " + alternatives(recipe.getReagent().ingredient().items()) + " -> " + describePotion(output));
        }
        if (lines.isEmpty()) lines.add(potion.isPresent() ? "no brewing recipe makes or uses it" : "not a brewing reagent");
        else lines.addFirst("brewing stand with blaze_powder fuel, 20s per brew (primitive brew)");
        return lines;
    }

    private static String brewingInput(BrewingRecipe recipe) {
        for (var item : recipe.getInput().ingredient().items().toList())
            for (var potion : BuiltInRegistries.POTION.asHolderIdMap()) {
                ItemStack candidate = PotionContents.createItemStack(item.value(), potion);
                if (recipe.getInput().test(candidate)) return describePotion(candidate);
            }
        return alternatives(recipe.getInput().ingredient().items());
    }

    private static String describePotion(ItemStack stack) {
        String item = shortId(RegistryIds.of(stack.getItem()));
        return stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).potion()
            .flatMap(Holder::unwrapKey).map(key -> item + "(" + shortId(key.identifier().toString()) + ")").orElse(item);
    }

    private static List<String> structure(MinecraftServer server, Identifier id) {
        var structure = reference(server, Registries.STRUCTURE, id).value();
        return List.of("type " + shortId(BuiltInRegistries.STRUCTURE_TYPE.getKey(structure.type()).toString()),
            "generates in " + holders(structure.biomes(), null),
            "placement " + structure.step().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' '),
            "its location is not known until explorers see it");
    }

    private static List<String> dimension(MinecraftServer server, Identifier id) {
        ServerLevel dimension = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (dimension == null) return List.of("not present on this server");
        var type = dimension.dimensionType();
        List<String> lines = new ArrayList<>();
        lines.add(type.hasSkyLight() ? "has daylight and sky" : "no sky light");
        if (type.hasCeiling()) lines.add("bedrock ceiling");
        if (type.hasFixedTime()) lines.add("time does not pass (fixed light)");
        lines.add("y " + type.minY() + " to " + (type.minY() + type.height() - 1));
        lines.add("coordinate scale " + type.coordinateScale() + " (one block here is that many overworld blocks)");
        if (type.hasEnderDragonFight()) lines.add("ender dragon fight");
        return lines;
    }

    private static <T> Holder.Reference<T> reference(MinecraftServer server, ResourceKey<? extends Registry<T>> registry, Identifier id) {
        return server.registryAccess().lookupOrThrow(registry).get(ResourceKey.create(registry, id))
            .orElseThrow(() -> new IllegalArgumentException("Unknown " + registry.identifier().getPath() + " " + id));
    }

    private static <T> String holders(HolderSet<T> set, Registry<T> registry) {
        var tag = set.unwrapKey();
        if (tag.isPresent()) return "#" + shortId(tag.get().location().toString());
        List<String> names = set.stream().map(holder -> holder.unwrapKey().map(key -> shortId(key.identifier().toString()))
            .orElseGet(() -> registry == null ? "?" : shortId(String.valueOf(registry.getKey(holder.value()))))).toList();
        return list(names);
    }

    private static String alternatives(Stream<Holder<Item>> items) {
        return KnowledgeQuery.alternatives(items.map(holder -> RegistryIds.of(holder.value())).toList());
    }

    private static <T> String tags(Stream<TagKey<T>> tags) {
        List<String> names = tags.map(tag -> "#" + shortId(tag.location().toString())).sorted().toList();
        return names.isEmpty() ? "no tags" : "tags " + list(names);
    }

    private static String stacks(List<ItemStack> stacks) {
        return list(stacks.stream().map(stack -> stack.getCount() + " " + shortId(RegistryIds.of(stack.getItem()))).toList());
    }

    private static String list(List<String> values) {
        String shown = String.join(", ", values.stream().limit(MAX_LISTED).toList());
        return values.size() > MAX_LISTED ? shown + " (+" + (values.size() - MAX_LISTED) + " more)" : shown;
    }

    private static String shortId(String id) {
        return KnowledgeQuery.shortId(id);
    }
}
