package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.BrewingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.BrewingStandBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Loads and unloads a nearby brewing stand one item per step, like the furnace primitive; the block
 * entity itself burns fuel and applies the live brewing recipes over vanilla brewing time.
 * Slots: three bottles, one ingredient, one fuel.
 */
public final class BrewAction implements WorldAction {
    private static final int BOTTLE_SLOTS = 3;
    private static final int INGREDIENT_SLOT = 3;
    private static final int FUEL_SLOT = 4;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        String operation = Arguments.required(arguments, "operation", "bottle, ingredient, fuel or collect");
        BlockPos pos = Workstations.findEditable(context, state -> state.getBlock() instanceof BrewingStandBlock);
        if (pos == null || !(context.level().getBlockEntity(pos) instanceof Container stand)) {
            context.report().accept("brew needs a brewing stand within 3 blocks that this kingdom may edit.");
            return Outcome.FAILURE;
        }
        SimpleContainer inventory = context.actor().getInventory();
        return switch (operation) {
            case "collect" -> collect(context, stand, inventory);
            case "bottle" -> bottle(stand, inventory, RegistryIds.item(Arguments.required(arguments, "item", "potion, splash_potion or lingering_potion")),
                arguments.get("potion"));
            case "ingredient" -> load(stand, inventory, INGREDIENT_SLOT, RegistryIds.item(Arguments.required(arguments, "item", "ingredient ID")));
            case "fuel" -> load(stand, inventory, FUEL_SLOT, RegistryIds.item(Arguments.required(arguments, "item", "fuel ID such as blaze_powder")));
            default -> throw new IllegalArgumentException("operation must be bottle, ingredient, fuel or collect");
        };
    }

    /** Puts one carried bottle (optionally of the named potion, e.g. water or awkward) into an empty bottle slot. */
    private static Outcome bottle(Container stand, SimpleContainer inventory, Item item, String potion) {
        Predicate<ItemStack> wanted = potion == null ? stack -> true : stack -> potionId(stack).equals(RegistryIds.id(potion).toString());
        int slot = CarriedStacks.find(inventory, item, wanted);
        if (slot < 0) return Outcome.FAILURE;
        ItemStack unit = inventory.getItem(slot).copyWithCount(1);
        for (int bottle = 0; bottle < BOTTLE_SLOTS; bottle++) {
            if (!stand.getItem(bottle).isEmpty() || !stand.canPlaceItem(bottle, unit)) continue;
            if (!CarriedStacks.exchange(inventory, List.of(new CarriedStacks.Take(slot, 1)), List.of())) return Outcome.FAILURE;
            stand.setItem(bottle, unit);
            stand.setChanged();
            return Outcome.SUCCESS;
        }
        return Outcome.FAILURE;
    }

    private static Outcome load(Container stand, SimpleContainer inventory, int target, Item item) {
        int slot = CarriedStacks.find(inventory, item);
        if (slot < 0) return Outcome.FAILURE;
        ItemStack unit = inventory.getItem(slot).copyWithCount(1);
        ItemStack present = stand.getItem(target);
        if (!stand.canPlaceItem(target, unit)) return Outcome.FAILURE;
        if (!present.isEmpty() && (!ItemStack.isSameItemSameComponents(present, unit) || present.getCount() >= stand.getMaxStackSize(unit)))
            return Outcome.FAILURE;
        if (!CarriedStacks.exchange(inventory, List.of(new CarriedStacks.Take(slot, 1)), List.of())) return Outcome.FAILURE;
        if (present.isEmpty()) stand.setItem(target, unit);
        else present.grow(1);
        stand.setChanged();
        return Outcome.SUCCESS;
    }

    /** Waits while the loaded ingredient still brews one of the bottles, then takes every bottle. */
    private static Outcome collect(ActionContext context, Container stand, SimpleContainer inventory) {
        ItemStack ingredient = stand.getItem(INGREDIENT_SLOT);
        List<ItemStack> bottles = new ArrayList<>();
        for (int bottle = 0; bottle < BOTTLE_SLOTS; bottle++) {
            ItemStack stack = stand.getItem(bottle);
            if (stack.isEmpty()) continue;
            if (!ingredient.isEmpty() && context.server().getRecipeManager()
                    .getRecipeFor(RecipeType.BREWING, new BrewingInput(stack, ingredient), context.level()).isPresent())
                return Outcome.RUNNING;
            bottles.add(stack);
        }
        if (bottles.isEmpty() || !CarriedStacks.exchange(inventory, List.of(), bottles)) return Outcome.FAILURE;
        for (int bottle = 0; bottle < BOTTLE_SLOTS; bottle++) stand.setItem(bottle, ItemStack.EMPTY);
        stand.setChanged();
        return Outcome.SUCCESS;
    }

    static String potionId(ItemStack stack) {
        return stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).potion()
            .flatMap(holder -> holder.unwrapKey()).map(key -> key.identifier().toString()).orElse("none");
    }
}
