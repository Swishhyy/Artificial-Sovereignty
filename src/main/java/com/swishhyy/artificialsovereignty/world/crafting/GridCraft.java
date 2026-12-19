package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import java.util.ArrayList;
import java.util.List;

/**
 * Grid crafting against the live recipe manager with the citizen's real stacks: each cell takes one
 * item from an actual inventory slot, so damaged tools (repair), dyed or enchanted inputs and other
 * component-carrying stacks reach the recipe as they are. Container remainders such as buckets and
 * bottles are returned, and nothing changes unless the result and every remainder fit.
 */
public final class GridCraft {
    private GridCraft() {}

    public static Outcome craft(ServerLevel level, SimpleContainer inventory, int size, String grid, String expected) {
        String[] cells = grid.split(",", -1);
        if (cells.length != size * size)
            throw new IllegalArgumentException("grid needs " + size * size + " comma-separated cells for size=" + size);
        Item wanted = expected == null ? null : RegistryIds.item(expected);
        SimpleContainer remaining = CarriedStacks.copy(inventory);
        List<ItemStack> stacks = new ArrayList<>();
        List<CarriedStacks.Take> takes = new ArrayList<>();
        for (String cell : cells) {
            String name = cell.trim();
            if (name.isEmpty() || name.equals("-")) {
                stacks.add(ItemStack.EMPTY);
                continue;
            }
            Item item = RegistryIds.item(name);
            int slot = CarriedStacks.find(remaining, item);
            if (slot < 0) return Outcome.FAILURE;
            stacks.add(remaining.getItem(slot).copyWithCount(1));
            remaining.getItem(slot).shrink(1);
            takes.add(new CarriedStacks.Take(slot, 1));
        }
        CraftingInput input = CraftingInput.of(size, size, stacks);
        var match = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        if (match.isEmpty()) return Outcome.FAILURE;
        var recipe = match.get().value();
        ItemStack result = recipe.assemble(input);
        if (result.isEmpty() || wanted != null && !result.is(wanted)) return Outcome.FAILURE;
        result.onCraftedBySystem(level);
        List<ItemStack> outputs = new ArrayList<>();
        outputs.add(result);
        outputs.addAll(recipe.getRemainingItems(input));
        return CarriedStacks.exchange(inventory, takes, outputs) ? Outcome.SUCCESS : Outcome.FAILURE;
    }
}
