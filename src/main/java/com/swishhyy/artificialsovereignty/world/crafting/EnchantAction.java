package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.Blocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Vanilla enchanting table: power comes from the bookshelves around a nearby table, the cost and the
 * enchantments are rolled with Minecraft's own EnchantmentHelper over the enchanting-table pool (so data
 * packs apply), option N spends N lapis lazuli and N experience levels and needs the rolled cost in levels.
 * The citizen cannot preview the offers; the roll happens when it enchants.
 */
public final class EnchantAction implements WorldAction {
    private static final int OPTIONS = 3;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Item item = RegistryIds.item(Arguments.required(arguments, "item", "the carried item to enchant"));
        int option = Arguments.integer(arguments, "option", OPTIONS, 1, OPTIONS);
        BlockPos table = Workstations.find(context, state -> state.is(Blocks.ENCHANTING_TABLE));
        if (table == null) return Outcome.FAILURE;
        SimpleContainer inventory = context.actor().getInventory();
        int slot = CarriedStacks.find(inventory, item, ItemStack::isEnchantable);
        if (slot < 0) {
            context.report().accept("enchant needs a carried, unenchanted, enchantable " + RegistryIds.of(item) + ".");
            return Outcome.FAILURE;
        }
        List<CarriedStacks.Take> lapis = CarriedStacks.plain(inventory, Items.LAPIS_LAZULI, option);
        if (lapis == null) return Outcome.FAILURE;
        var level = context.level();
        var random = level.getRandom();
        ItemStack stack = inventory.getItem(slot).copyWithCount(1);
        int cost = EnchantmentHelper.getEnchantmentCost(random, option - 1, bookshelves(context, table), stack);
        int stored = ExperienceLevels.levelOf(context.citizen().experiencePoints);
        if (cost < option || stored < cost) {
            context.report().accept("enchant option " + option + " needs " + Math.max(cost, option) + " levels; " + stored + " stored.");
            return Outcome.FAILURE;
        }
        var pool = context.server().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
            .get(EnchantmentTags.IN_ENCHANTING_TABLE).stream().flatMap(HolderSet::stream);
        List<EnchantmentInstance> rolled = new ArrayList<>(EnchantmentHelper.selectEnchantment(random, stack, cost, pool));
        if (stack.is(Items.BOOK) && rolled.size() > 1) rolled.remove(random.nextInt(rolled.size()));
        if (rolled.isEmpty()) return Outcome.FAILURE;
        ItemStack result = stack.is(Items.BOOK) ? stack.transmuteCopy(Items.ENCHANTED_BOOK, 1) : stack;
        for (EnchantmentInstance instance : rolled) result.enchant(instance.enchantment(), instance.level());
        List<CarriedStacks.Take> takes = new ArrayList<>(lapis);
        takes.add(new CarriedStacks.Take(slot, 1));
        if (!CarriedStacks.exchange(inventory, takes, List.of(result))) return Outcome.FAILURE;
        context.citizen().experiencePoints = ExperienceLevels.spendLevels(context.citizen().experiencePoints, option);
        return Outcome.SUCCESS;
    }

    private static int bookshelves(ActionContext context, BlockPos table) {
        int count = 0;
        for (BlockPos offset : EnchantingTableBlock.BOOKSHELF_OFFSETS)
            if (EnchantingTableBlock.isValidBookShelf(context.level(), table, offset)) count++;
        return count;
    }
}
