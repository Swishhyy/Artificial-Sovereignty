package com.swishhyy.artificialsovereignty.world.livestock;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.farming.Livestock;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import java.util.Map;

/**
 * feed_animal: species, optional radius 1-16. Feeds one carried food the species eats to the nearest young
 * animal on the kingdom's land, which grows up faster by vanilla's 10% of its remaining time.
 */
public final class FeedAnimalAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        EntityType<?> species = Livestock.species(args);
        Animal young = Livestock.nearby(context, Animal.class, Livestock.radius(args),
            animal -> animal.getType() == species && animal.isBaby() && animal.canAgeUp()).stream().findFirst().orElse(null);
        if (young == null) return Outcome.FAILURE;
        SimpleContainer inventory = context.actor().getInventory();
        int foodSlot = -1;
        for (int slot = 0; slot < inventory.getContainerSize() && foodSlot < 0; slot++)
            if (young.isFood(inventory.getItem(slot))) foodSlot = slot;
        if (foodSlot < 0) {
            context.report().accept("feed_animal carries no food that young " + species.getDescription().getString() + " eat.");
            return Outcome.FAILURE;
        }
        Outcome reach = Livestock.reach(context, young);
        if (reach != Outcome.SUCCESS) return reach;
        inventory.removeItem(foodSlot, 1);
        young.ageUp(AgeableMob.getSpeedUpSecondsWhenFeeding(-young.getAge()), true);
        return Outcome.SUCCESS;
    }
}
