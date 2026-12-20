package com.swishhyy.artificialsovereignty.world.retaliation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.military.Engagement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.TamableAnimal;
import java.util.Comparator;
import java.util.Map;

/**
 * harm_pet: player=Name, optional radius 1-16 (default 16). Strikes the nearest visible tamed animal that player owns
 * with the held weapon, one paced blow per step like attack; the owner must be online and harmable. Counts as a
 * retaliation once the pet dies. Pets standing in protected areas or other kingdoms' claims are left alone.
 */
public final class HarmPetAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ServerPlayer owner = Retaliation.target(context, args, "harm_pet", true);
        if (owner == null) return Outcome.FAILURE;
        int radius = GatheringSupport.number(args, "radius", 16, 1, 16);
        var actor = context.actor();
        TamableAnimal pet = context.level().getEntitiesOfClass(TamableAnimal.class, actor.getBoundingBox().inflate(radius),
                animal -> ownedBy(animal, owner) && actor.hasLineOfSight(animal) && context.mayEdit().test(animal.blockPosition()))
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
        if (pet == null) {
            context.report().accept("harm_pet: no visible pet of " + owner.getName().getString() + " within " + radius + " blocks.");
            return Outcome.FAILURE;
        }
        ActionContext striking = new ActionContext(context.server(), context.settings(), context.kingdom(), context.citizen(), actor,
            context.king(), context.mayEdit(), target -> target == pet && ownedBy(pet, owner), context.report());
        Outcome blow = Engagement.strike(striking, pet);
        if (!pet.isAlive()) {
            Retaliation.completed(context, owner, "killed a " + pet.getType().getDescription().getString().toLowerCase(java.util.Locale.ROOT));
            return Outcome.SUCCESS;
        }
        return blow == Outcome.SUCCESS ? Outcome.RUNNING : blow;
    }

    static boolean ownedBy(TamableAnimal animal, ServerPlayer owner) {
        var reference = animal.getOwnerReference();
        return animal.isAlive() && animal.isTame() && reference != null && reference.getUUID().equals(owner.getUUID());
    }
}
