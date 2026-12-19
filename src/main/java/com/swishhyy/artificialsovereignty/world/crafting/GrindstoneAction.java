package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Vanilla grindstone at a nearby grindstone: strips every non-curse enchantment from a carried item
 * (an enchanted book left without enchantments becomes a book) and drops the vanilla experience as real
 * orbs at the grindstone, which collect_experience can absorb. With a second identical damageable item
 * the two are combined with a 5% durability bonus first.
 */
public final class GrindstoneAction implements WorldAction {
    private static final int COMBINE_BONUS_PERCENT = 5;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Item item = RegistryIds.item(Arguments.required(arguments, "item", "the carried item to grind"));
        boolean combine = "true".equals(arguments.get("combine"));
        BlockPos grindstone = Workstations.find(context, state -> state.is(Blocks.GRINDSTONE));
        if (grindstone == null) return Outcome.FAILURE;
        SimpleContainer inventory = context.actor().getInventory();
        SimpleContainer remaining = CarriedStacks.copy(inventory);
        List<CarriedStacks.Take> takes = new ArrayList<>();
        int first = CarriedStacks.find(remaining, item);
        if (first < 0) return Outcome.FAILURE;
        ItemStack result = remaining.getItem(first).copyWithCount(1);
        remaining.getItem(first).shrink(1);
        takes.add(new CarriedStacks.Take(first, 1));
        if (combine) {
            int second = CarriedStacks.find(remaining, item);
            if (second < 0 || !result.isDamageableItem()) return Outcome.FAILURE;
            ItemStack other = remaining.getItem(second);
            int max = result.getMaxDamage();
            int durability = (max - result.getDamageValue()) + (max - other.getDamageValue()) + max * COMBINE_BONUS_PERCENT / 100;
            ItemEnchantments.Mutable merged = new ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(result));
            for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(other).entrySet())
                merged.upgrade(entry.getKey(), entry.getIntValue());
            EnchantmentHelper.setEnchantments(result, merged.toImmutable());
            result.setDamageValue(Math.max(0, max - durability));
            takes.add(new CarriedStacks.Take(second, 1));
        }
        int experience = strip(result);
        if (experience == 0 && !combine) {
            context.report().accept("grindstone: " + RegistryIds.of(item) + " carries no removable enchantment.");
            return Outcome.FAILURE;
        }
        ItemStack output = result.is(Items.ENCHANTED_BOOK) && EnchantmentHelper.getEnchantmentsForCrafting(result).isEmpty()
            ? result.transmuteCopy(Items.BOOK, 1) : result;
        if (!CarriedStacks.exchange(inventory, takes, List.of(output))) return Outcome.FAILURE;
        if (experience > 0) {
            int half = (experience + 1) / 2;
            ExperienceOrb.award(context.level(), net.minecraft.world.phys.Vec3.atCenterOf(grindstone), half + context.level().getRandom().nextInt(half));
        }
        return Outcome.SUCCESS;
    }

    /** Removes non-curse enchantments and resets the work penalty for the curses left; returns their total minimum cost. */
    private static int strip(ItemStack stack) {
        int experience = 0;
        ItemEnchantments.Mutable kept = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
            if (entry.getKey().is(EnchantmentTags.CURSE)) kept.set(entry.getKey(), entry.getIntValue());
            else experience += entry.getKey().value().getMinCost(entry.getIntValue());
        }
        EnchantmentHelper.setEnchantments(stack, kept.toImmutable());
        int penalty = 0;
        for (int curse = 0; curse < kept.keySet().size(); curse++) penalty = AnvilMenu.calculateIncreasedRepairCost(penalty);
        stack.set(DataComponents.REPAIR_COST, penalty);
        return experience;
    }
}
