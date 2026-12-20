package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.block.Blocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Applies a live smithing recipe at a nearby smithing table to the citizen's real carried stacks, so a
 * damaged or enchanted base keeps its damage and enchantments through a netherite upgrade and armor
 * trims work, exactly as the recipe assembles them. Each input consumes one item from its own slot.
 */
public final class SmithAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        if (!arguments.containsKey("base")) throw new IllegalArgumentException("Missing base item");
        Outcome station = Workstations.reach(context, Blocks.SMITHING_TABLE);
        if (station != Outcome.SUCCESS) return station;
        SimpleContainer inventory = context.actor().getInventory();
        SimpleContainer remaining = CarriedStacks.copy(inventory);
        List<CarriedStacks.Take> takes = new ArrayList<>();
        ItemStack template = take(remaining, arguments.get("template"), takes);
        ItemStack base = take(remaining, arguments.get("base"), takes);
        ItemStack addition = take(remaining, arguments.get("addition"), takes);
        if (base == null || template == null || addition == null) return Outcome.FAILURE;
        var input = new SmithingRecipeInput(template, base, addition);
        var match = context.server().getRecipeManager().getRecipeFor(RecipeType.SMITHING, input, context.level());
        if (match.isEmpty()) return Outcome.FAILURE;
        ItemStack result = match.get().value().assemble(input);
        if (result.isEmpty()) return Outcome.FAILURE;
        return CarriedStacks.exchange(inventory, takes, List.of(result)) ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    /** One carried item for an input slot: EMPTY when the slot is unused, null when it is not carried. */
    private static ItemStack take(SimpleContainer remaining, String id, List<CarriedStacks.Take> takes) {
        if (id == null) return ItemStack.EMPTY;
        int slot = CarriedStacks.find(remaining, RegistryIds.item(id));
        if (slot < 0) return null;
        ItemStack stack = remaining.getItem(slot).copyWithCount(1);
        remaining.getItem(slot).shrink(1);
        takes.add(new CarriedStacks.Take(slot, 1));
        return stack;
    }
}
