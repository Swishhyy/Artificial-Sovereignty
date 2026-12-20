package com.swishhyy.artificialsovereignty.world.livestock;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.farming.FarmingSettings;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.farming.Livestock;
import com.swishhyy.artificialsovereignty.world.military.Engagement;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import java.util.Comparator;
import java.util.Map;

/**
 * hunt: species, optional radius 1-16 (default 8), optional keep=N to spare N adults for breeding, only when farming.json allowHunting is true. Strikes the
 * nearest visible adult of that species with the held weapon like attack does; the animal drops its real
 * loot when it dies. Pets, named animals, animals led by a player and animals in another kingdom's claim
 * or a protected area are never hunted. Succeeds on each landed blow; loop until the target is gone.
 */
public final class HuntAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        if (!FarmingSettings.active().allowHunting()) {
            context.report().accept("hunt is disabled by the server (farming.json allowHunting).");
            return Outcome.FAILURE;
        }
        EntityType<?> species = Livestock.species(args);
        int radius = Livestock.radius(args);
        var actor = context.actor();
        Animal prey = context.level().getEntitiesOfClass(Animal.class, actor.getBoundingBox().inflate(radius),
                animal -> huntable(context, animal) && animal.getType() == species && actor.distanceTo(animal) <= radius && actor.hasLineOfSight(animal))
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
        if (prey == null) return Outcome.FAILURE;
        // keep=N spares a breeding stock: no blow while N or fewer adults of the species are within twice the radius.
        int keep = com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport.number(args, "keep", 0, 0, 64);
        if (keep > 0 && context.level().getEntitiesOfClass(Animal.class, actor.getBoundingBox().inflate(radius * 2.0),
                animal -> animal.getType() == species && animal.isAlive() && !animal.isBaby()).size() <= keep) {
            context.report().accept("hunt kept " + keep + " adult " + species.getDescription().getString() + " for breeding.");
            return Outcome.FAILURE;
        }
        // Engagement re-checks permission on each blow; for a hunt only this kind of animal is a permitted target.
        ActionContext hunting = new ActionContext(context.server(), context.settings(), context.kingdom(), context.citizen(), actor,
            context.king(), context.mayEdit(), target -> target == prey && huntable(context, target), context.report());
        return Engagement.strike(hunting, prey);
    }

    static boolean huntable(ActionContext context, LivingEntity target) {
        return target instanceof Animal animal && animal.isAlive() && !animal.isBaby() && Livestock.unclaimed(animal)
            && !(animal.getLeashHolder() instanceof Player) && LureAction.mayTake(context, animal.blockPosition());
    }
}
