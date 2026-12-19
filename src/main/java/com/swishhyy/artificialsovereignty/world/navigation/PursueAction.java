package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.ActionRegistry;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.Comparator;
import java.util.Map;

/**
 * "pursue": chase one permitted hostile, chosen by name when it is in sight, beyond the attack
 * primitive's reach, and strike once it is close and visible. Succeeds when a blow fells it; fails
 * when it escapes the range, unloads or dies otherwise, or the kingdom may no longer attack it.
 */
public final class PursueAction implements WorldAction {
    private static final int MIN_RANGE = 16;
    private static final int MAX_RANGE = 64;
    private static final int DEFAULT_RANGE = 48;
    /** Within this distance and in sight the attack primitive takes over. */
    private static final double STRIKE_RANGE = 24;
    private static final double CHASE_SPEED = 1.0;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        String name = arguments.get("name");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("pursue needs name (e.g. Zombie or a player name)");
        int range = NavigationArguments.bounded(arguments, "range", DEFAULT_RANGE, MIN_RANGE, MAX_RANGE);
        Villager actor = context.actor();
        NavigationRecord record = NavigationRecord.of(context.citizen());
        if (context.actionTicks() == 1 || record.pursuit == null) {
            LivingEntity quarry = sighted(context, name, range);
            if (quarry == null) {
                context.report().accept("No permitted " + name + " in sight within " + range + " blocks to pursue");
                return Outcome.FAILURE;
            }
            record.pursuit = quarry.getUUID();
        }
        Entity found = context.level().getEntity(record.pursuit);
        if (!(found instanceof LivingEntity quarry) || quarry.isDeadOrDying() || actor.distanceTo(quarry) > range
            || !context.mayAttack().test(quarry)) {
            record.pursuit = null;
            actor.getNavigation().stop();
            context.report().accept("Lost the pursuit of " + name + " near " + actor.blockPosition().toShortString());
            return Outcome.FAILURE;
        }
        if (actor.distanceTo(quarry) <= STRIKE_RANGE && actor.hasLineOfSight(quarry)) {
            ActionRegistry.get("attack").perform(context, Map.of("name", name));
            if (!quarry.isDeadOrDying()) return Outcome.RUNNING;
            record.pursuit = null;
            return Outcome.SUCCESS;
        }
        if (!actor.getNavigation().moveTo(quarry, CHASE_SPEED)) {
            record.pursuit = null;
            context.report().accept("No path after " + name + " from " + actor.blockPosition().toShortString());
            return Outcome.FAILURE;
        }
        return Outcome.RUNNING;
    }

    private static LivingEntity sighted(ActionContext context, String name, int range) {
        Villager actor = context.actor();
        return context.level().getEntitiesOfClass(LivingEntity.class, actor.getBoundingBox().inflate(range),
                e -> e != actor && e.isAlive() && actor.distanceTo(e) <= range && name.equals(e.getName().getString())
                    && context.mayAttack().test(e) && actor.hasLineOfSight(e))
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
    }
}
