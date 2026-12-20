package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.component.DataComponents;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import java.util.Map;

/**
 * "drink": drink one carried potion (optionally one with effect=&lt;id&gt;, e.g. healing), applying its vanilla
 * effects to the drinker after the vanilla 1.6 s drinking time; the glass bottle returns to inventory.
 */
public final class DrinkAction implements WorldAction {
    /** Vanilla drinking takes 32 ticks; citizens act about once per second. */
    static final int DRINK_STEPS = 2;
    private static final float FULL_STRENGTH = 1.0f;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        Citizen actor = context.actor();
        var inventory = actor.getInventory();
        int slot = Potions.find(inventory, Items.POTION, arguments.get("effect"));
        if (slot < 0) {
            context.report().accept(Engagement.shortId(context.citizen().uuid) + " has no potion" + (arguments.containsKey("effect") ? " of " + arguments.get("effect") : "") + " to drink");
            return Outcome.FAILURE;
        }
        if (context.actionTicks() < DRINK_STEPS) return Outcome.RUNNING;
        ItemStack potion = inventory.removeItem(slot, 1);
        potion.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).applyToLivingEntity(actor, FULL_STRENGTH);
        ItemStack bottle = inventory.addItem(new ItemStack(Items.GLASS_BOTTLE));
        if (!bottle.isEmpty()) actor.spawnAtLocation(context.level(), bottle);
        return Outcome.SUCCESS;
    }
}
