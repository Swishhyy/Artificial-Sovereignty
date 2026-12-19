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
        ItemStack shears = context.actor().getMainHandItem();
        if (!shears.is(Items.SHEARS)) {
            context.report().accept("shear requires shears in the main hand.");
            return Outcome.FAILURE;
        }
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
