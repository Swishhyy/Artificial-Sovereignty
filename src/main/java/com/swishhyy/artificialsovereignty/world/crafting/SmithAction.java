package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.block.Blocks;
import java.util.HashMap;
import java.util.Map;

/**
 * Applies a live smithing recipe at a nearby smithing table to plain carried items.
 * Only plain inputs and results are supported, so damaged or enchanted bases and armor trims are refused.
 */
public final class SmithAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Map<Item, Integer> inputs = new HashMap<>();
        ItemStack template = slot(arguments.get("template"), inputs);
        ItemStack base = slot(arguments.get("base"), inputs);
        ItemStack addition = slot(arguments.get("addition"), inputs);
        if (base.isEmpty()) throw new IllegalArgumentException("Missing base item");
        if (!Workstations.nearby(context, Blocks.SMITHING_TABLE)) return Outcome.FAILURE;
        var input = new SmithingRecipeInput(template, base, addition);
        var match = context.server().getRecipeManager().getRecipeFor(RecipeType.SMITHING, input, context.level());
        if (match.isEmpty()) return Outcome.FAILURE;
        ItemStack result = match.get().value().assemble(input);
        if (!Workstations.ordinary(result)) return Outcome.FAILURE;
        return Workstations.exchange(context.actor().getInventory(), inputs, result) ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    private static ItemStack slot(String id, Map<Item, Integer> inputs) {
        if (id == null) return ItemStack.EMPTY;
        Item item = RegistryIds.item(id);
        inputs.merge(item, 1, Integer::sum);
        return new ItemStack(item);
    }
}
