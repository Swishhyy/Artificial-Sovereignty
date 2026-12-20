package com.swishhyy.artificialsovereignty.world.knowledge;

import com.swishhyy.artificialsovereignty.knowledge.KnowledgeQuery;
import com.swishhyy.artificialsovereignty.world.crafting.RegistryIds;
import com.swishhyy.artificialsovereignty.world.crafting.RecipeKnowledge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * "obtain:ITEM": the ways to come by an item, so a King weighs routes instead of fixing on one. Facts only:
 * recipes that make it, blocks whose real loot drops it, and the routes no registry can list.
 */
final class ObtainKnowledge {
    /** Blocks named per item at most, so a common drop such as cobblestone stays one line. */
    static final int MAX_BLOCKS = 6;
    private static final String OTHER_ROUTES = "also weigh: trading with villagers or other kingdoms, chests in structures"
        + " (structure:ID; scouts find them), mob drops (mob:ID), and players";

    // shortcut: built once per server process from sampled loot; a datapack reload keeps the old table until restart.
    private static Map<Item, TreeSet<String>> droppedBy;

    private ObtainKnowledge() {}

    static String answer(MinecraftServer server, String term, String subject, ServerLevel level, BlockPos origin) {
        Item item = RegistryIds.item(subject);
        List<String> lines = new ArrayList<>();
        List<String> stations = RecipeKnowledge.stationsMaking(server, item);
        if (!stations.isEmpty()) lines.add("made at " + String.join(", ", stations) + " (recipe:" + subject + " for ingredients)");
        if (level != null && origin != null) {
            var blocks = drops(level, origin).get(item);
            if (blocks != null) lines.add("mined or broken from " + String.join(", ", blocks.stream().limit(MAX_BLOCKS).toList())
                + (blocks.size() > MAX_BLOCKS ? " and " + (blocks.size() - MAX_BLOCKS) + " more" : "") + " (tool: for the tool)");
        }
        lines.add(OTHER_ROUTES);
        return KnowledgeQuery.answer(term, lines, "");
    }

    /** Item to the blocks that drop it when broken by hand or with a pickaxe, sampled from real loot tables once. */
    private static synchronized Map<Item, TreeSet<String>> drops(ServerLevel level, BlockPos origin) {
        if (droppedBy != null) return droppedBy;
        Map<Item, TreeSet<String>> table = new HashMap<>();
        for (ItemStack tool : List.of(ItemStack.EMPTY, new ItemStack(Items.NETHERITE_PICKAXE), new ItemStack(Items.NETHERITE_SHOVEL),
                new ItemStack(Items.NETHERITE_AXE), new ItemStack(Items.SHEARS)))
            for (Block block : BuiltInRegistries.BLOCK) {
                if (block.defaultDestroyTime() < 0) continue;
                List<ItemStack> loot;
                try {
                    loot = Block.getDrops(block.defaultBlockState(), level, origin, null, null, tool);
                } catch (RuntimeException unsuitable) {
                    continue; // some loot needs context a lone sample lacks
                }
                String name = KnowledgeQuery.shortId(BuiltInRegistries.BLOCK.getKey(block).toString());
                for (ItemStack drop : loot) if (!drop.isEmpty()) table.computeIfAbsent(drop.getItem(), key -> new TreeSet<>()).add(name);
            }
        return droppedBy = table;
    }
}
