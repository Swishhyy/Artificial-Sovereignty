package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import java.util.List;
import java.util.Map;

/** Fills one carried glass bottle from a water source within reach, as a player does; the water stays. */
public final class FillBottleAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        if (Workstations.find(context, state -> state.getFluidState().is(FluidTags.WATER) && state.getFluidState().isSource()) == null) {
            context.report().accept("fill_bottle needs a water source within 3 blocks.");
            return Outcome.FAILURE;
        }
        var inventory = context.actor().getInventory();
        var bottles = CarriedStacks.plain(inventory, Items.GLASS_BOTTLE, 1);
        if (bottles == null) return Outcome.FAILURE;
        return CarriedStacks.exchange(inventory, bottles, List.of(PotionContents.createItemStack(Items.POTION, Potions.WATER)))
            ? Outcome.SUCCESS : Outcome.FAILURE;
    }
}
