package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.block.Blocks;
import java.util.Map;

/** Cuts one carried input item at a nearby stonecutter using the live stonecutting recipes. */
public final class StonecutAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Item input = RegistryIds.item(arguments.get("item"));
        Item wanted = RegistryIds.item(arguments.get("output"));
        Outcome station = Workstations.reach(context, Blocks.STONECUTTER);
        if (station != Outcome.SUCCESS) return station;
        var recipeInput = new SingleRecipeInput(new ItemStack(input));
        ItemStack result = context.server().getRecipeManager().getRecipes().stream()
            .filter(holder -> holder.value().getType() == RecipeType.STONECUTTING)
            .map(holder -> (StonecutterRecipe) holder.value())
            .filter(recipe -> recipe.matches(recipeInput, context.level()))
            .map(recipe -> recipe.assemble(recipeInput))
            .filter(stack -> stack.is(wanted))
            .findFirst().orElse(ItemStack.EMPTY);
        if (!Workstations.ordinary(result)) return Outcome.FAILURE;
        return Workstations.exchange(context.actor().getInventory(), Map.of(input, 1), result)
            ? Outcome.SUCCESS : Outcome.FAILURE;
    }
}
