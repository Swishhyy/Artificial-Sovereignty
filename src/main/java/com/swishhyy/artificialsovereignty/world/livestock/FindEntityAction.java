package com.swishhyy.artificialsovereignty.world.livestock;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.farming.Livestock;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import java.util.Comparator;
import java.util.Map;

/**
 * find_entity: species, radius 1-32 (default 16), optional young=true|false. Remembers where the nearest
 * living animal of that species the actor can see stands, for move_to, lure or a pen check.
 */
public final class FindEntityAction implements WorldAction {
    static final int DEFAULT_RADIUS = 16;
    static final int MAX_RADIUS = 32;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        EntityType<?> species = Livestock.species(args);
        int radius = GatheringSupport.number(args, "radius", DEFAULT_RADIUS, 1, MAX_RADIUS);
        String young = args.get("young");
        if (young != null && !young.matches("true|false")) throw new IllegalArgumentException("young must be true or false");
        var actor = context.actor();
        LivingEntity found = context.level().getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(radius),
                entity -> entity.getType() == species && entity.isAlive() && entity != actor && actor.distanceTo(entity) <= radius
                    && (young == null || (entity instanceof AgeableMob ageable && ageable.isBaby()) == Boolean.parseBoolean(young))
                    && actor.hasLineOfSight(entity))
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
        context.citizen().targetBlock = found == null ? null : found.blockPosition().asLong();
        return found == null ? Outcome.FAILURE : Outcome.SUCCESS;
    }
}
