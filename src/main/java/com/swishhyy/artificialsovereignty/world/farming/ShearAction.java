package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Map;

/** shear: shears the nearest woolly adult sheep with held shears; wool drops beside the sheep. */
public final class ShearAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        if (!com.swishhyy.artificialsovereignty.world.gathering.SelectToolAction.hold(context, stack -> stack.is(Items.SHEARS))) {
            context.report().accept("shear needs shears: carry a pair (craft from 2 iron ingots, or take them from storage).");
            return Outcome.FAILURE;
        }
        ItemStack shears = context.actor().getMainHandItem();
        Sheep sheep = Livestock.nearby(context, Sheep.class, Livestock.radius(args), Sheep::readyForShearing)
            .stream().findFirst().orElse(null);
        if (sheep == null) return Outcome.FAILURE;
        Outcome reach = Livestock.reach(context, sheep);
        if (reach != Outcome.SUCCESS) return reach;
        sheep.shear(context.level(), SoundSource.NEUTRAL, shears);
        shears.hurtAndBreak(1, context.actor(), EquipmentSlot.MAINHAND);
        return Outcome.SUCCESS;
    }
}
