package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.item.Items;
import java.util.Map;

/** milk: fills one empty bucket from inventory at the nearest adult cow or mooshroom. */
public final class MilkAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        SimpleContainer inventory = context.actor().getInventory();
        if (PhysicalInventory.count(inventory, Items.BUCKET) < 1 || PhysicalInventory.capacity(inventory, Items.MILK_BUCKET) < 1) {
            context.report().accept("milk needs an empty bucket and space for a milk bucket.");
            return Outcome.FAILURE;
        }
        AbstractCow cow = Livestock.nearby(context, AbstractCow.class, Livestock.radius(args), animal -> !animal.isBaby())
            .stream().findFirst().orElse(null);
        if (cow == null) return Outcome.FAILURE;
        Outcome reach = Livestock.reach(context, cow);
        if (reach != Outcome.SUCCESS) return reach;
        PhysicalInventory.take(inventory, Items.BUCKET, 1);
        PhysicalInventory.put(inventory, Items.MILK_BUCKET, 1);
        cow.playSound(SoundEvents.COW_MILK, 1.0f, 1.0f);
        return Outcome.SUCCESS;
    }
}
