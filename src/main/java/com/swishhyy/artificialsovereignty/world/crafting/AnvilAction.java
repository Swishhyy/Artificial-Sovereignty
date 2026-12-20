package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.AnvilBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Vanilla anvil work at a nearby anvil: repair with the item's repair material (a quarter of maximum
 * durability per unit), combine two of the same item or apply an enchanted book (durability and
 * enchantments merge, incompatible ones are dropped), and rename. Costs whole experience levels from
 * the citizen's store, including the prior-work penalty; costs of 40 or more are refused as in survival.
 * Like a player's anvil, each use has a 12% chance to damage the anvil, so edit rights are required.
 */
public final class AnvilAction implements WorldAction {
    private static final int TOO_EXPENSIVE = 40;
    private static final float DAMAGE_CHANCE = 0.12f;
    private static final int REPAIR_DIVISOR = 4;
    private static final int COMBINE_BONUS_PERCENT = 12;
    private static final int COMBINE_REPAIR_COST = 2;
    private static final int RENAME_COST = 1;

    /** The planned result: what it costs in levels and how many addition items it consumes. */
    private record Plan(ItemStack result, int cost, int additionUsed) {}

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Item baseItem = RegistryIds.item(Arguments.required(arguments, "item", "the carried item to work"));
        Item additionItem = arguments.containsKey("addition") ? RegistryIds.item(arguments.get("addition")) : null;
        String name = arguments.containsKey("name") ? Arguments.text(arguments.get("name"), AnvilMenu.MAX_NAME_LENGTH) : null;
        if (additionItem == null && name == null) throw new IllegalArgumentException("anvil needs addition=<item> and/or name=<text>");
        BlockPos anvil = Workstations.findEditable(context, state -> state.is(BlockTags.ANVIL));
        if (anvil == null) {
            context.report().accept("anvil needs an anvil within 3 blocks that this kingdom may edit.");
            return Outcome.FAILURE;
        }
        SimpleContainer inventory = context.actor().getInventory();
        SimpleContainer remaining = CarriedStacks.copy(inventory);
        int baseSlot = CarriedStacks.find(remaining, baseItem);
        if (baseSlot < 0) return Outcome.FAILURE;
        ItemStack base = remaining.getItem(baseSlot).copyWithCount(1);
        remaining.getItem(baseSlot).shrink(1);
        int additionSlot = additionItem == null ? -1 : CarriedStacks.find(remaining, additionItem);
        if (additionItem != null && additionSlot < 0) return Outcome.FAILURE;
        ItemStack addition = additionSlot < 0 ? ItemStack.EMPTY : remaining.getItem(additionSlot);
        Plan plan = plan(base, addition, name);
        if (plan == null) {
            context.report().accept("anvil: nothing to repair, combine or rename with those items.");
            return Outcome.FAILURE;
        }
        int levels = ExperienceLevels.levelOf(context.citizen().experiencePoints);
        if (plan.cost() >= TOO_EXPENSIVE || plan.cost() > levels) {
            context.report().accept("anvil costs " + plan.cost() + " levels (" + levels + " stored"
                + (plan.cost() >= TOO_EXPENSIVE ? ", too expensive" : "") + ").");
            return Outcome.FAILURE;
        }
        List<CarriedStacks.Take> takes = new ArrayList<>(List.of(new CarriedStacks.Take(baseSlot, 1)));
        if (plan.additionUsed() > 0) takes.add(new CarriedStacks.Take(additionSlot, plan.additionUsed()));
        if (!CarriedStacks.exchange(inventory, takes, List.of(plan.result()))) return Outcome.FAILURE;
        context.citizen().experiencePoints = ExperienceLevels.spendLevels(context.citizen().experiencePoints, plan.cost());
        wear(context, anvil);
        return Outcome.SUCCESS;
    }

    /** Null when the inputs produce no change. */
    static Plan plan(ItemStack base, ItemStack addition, String name) {
        ItemStack result = base.copy();
        int cost = 0;
        int used = 0;
        int priorWork = base.getOrDefault(DataComponents.REPAIR_COST, 0) + addition.getOrDefault(DataComponents.REPAIR_COST, 0);
        if (!addition.isEmpty()) {
            if (result.isDamageableItem() && result.isValidRepairItem(addition)) {
                int perUnit = Math.max(1, result.getMaxDamage() / REPAIR_DIVISOR);
                while (used < addition.getCount() && result.getDamageValue() > 0) {
                    result.setDamageValue(Math.max(0, result.getDamageValue() - perUnit));
                    used++;
                    cost++;
                }
                if (used == 0) return null;
            } else {
                boolean book = addition.has(DataComponents.STORED_ENCHANTMENTS);
                if (!book && !addition.is(base.getItem())) return null;
                used = 1;
                if (!book && result.isDamageableItem() && result.isDamaged()) {
                    int max = result.getMaxDamage();
                    int durability = (max - base.getDamageValue()) + (max - addition.getDamageValue()) + max * COMBINE_BONUS_PERCENT / 100;
                    result.setDamageValue(Math.max(0, max - durability));
                    cost += COMBINE_REPAIR_COST;
                }
                int merged = mergeEnchantments(result, addition, book);
                if (merged < 0 && cost == 0) return null;
                cost += Math.max(0, merged);
            }
        }
        int renameCost = 0;
        if (name != null && !name.equals(base.getHoverName().getString())) {
            if (name.isEmpty()) result.remove(DataComponents.CUSTOM_NAME);
            else result.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            renameCost = RENAME_COST;
            cost += renameCost;
        }
        if (cost == 0) return null;
        int previous = Math.max(base.getOrDefault(DataComponents.REPAIR_COST, 0), addition.getOrDefault(DataComponents.REPAIR_COST, 0));
        result.set(DataComponents.REPAIR_COST, cost == renameCost ? previous : AnvilMenu.calculateIncreasedRepairCost(previous));
        return new Plan(result, cost + priorWork, used);
    }

    /** Level cost of the merged enchantments, or -1 when none could be applied. */
    private static int mergeEnchantments(ItemStack result, ItemStack addition, boolean book) {
        ItemEnchantments.Mutable target = new ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(result));
        int cost = 0;
        boolean applied = false;
        for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(addition).entrySet()) {
            var enchantment = entry.getKey();
            int offered = entry.getIntValue();
            int current = target.getLevel(enchantment);
            boolean compatible = enchantment.value().canEnchant(result) || result.has(DataComponents.STORED_ENCHANTMENTS);
            for (var existing : target.keySet())
                if (!existing.equals(enchantment) && !Enchantment.areCompatible(existing, enchantment)) {
                    compatible = false;
                    cost++;
                }
            if (!compatible) continue;
            int level = Math.min(current == offered ? offered + 1 : Math.max(offered, current), enchantment.value().getMaxLevel());
            target.set(enchantment, level);
            int anvilCost = book ? Math.max(1, enchantment.value().getAnvilCost() / 2) : enchantment.value().getAnvilCost();
            cost += anvilCost * level;
            applied = true;
        }
        if (!applied) return -1;
        EnchantmentHelper.setEnchantments(result, target.toImmutable());
        return cost;
    }

    private static void wear(ActionContext context, BlockPos anvil) {
        var level = context.level();
        if (level.getRandom().nextFloat() >= DAMAGE_CHANCE) return;
        var damaged = AnvilBlock.damage(level.getBlockState(anvil));
        if (damaged == null) level.removeBlock(anvil, false);
        else level.setBlockAndUpdate(anvil, damaged);
    }
}
