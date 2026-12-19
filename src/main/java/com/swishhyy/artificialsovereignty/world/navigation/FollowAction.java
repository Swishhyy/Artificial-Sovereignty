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
 * "follow" and "escort": keep within a distance of the King, a fellow citizen or a player for a bounded
 * number of steps, then succeed (loop the state to keep going). An escort also engages permitted
 * hostiles it can see near the escorted entity, through the attack primitive. Fails when the target
 * is no longer loaded nearby or cannot be reached.
 */
public final class FollowAction implements WorldAction {
    private static final int MIN_DISTANCE = 2;
    private static final int MAX_DISTANCE = 16;
    private static final int DEFAULT_DISTANCE = 3;
    /** Steps (about one per second); stays under the runtime's per-state attempt cap. */
    private static final int MIN_STEPS = 10;
    private static final int MAX_STEPS = 120;
    private static final int DEFAULT_STEPS = 60;
    private static final int MIN_RADIUS = 4;
    private static final int MAX_RADIUS = 24;
    private static final int DEFAULT_RADIUS = 12;
    private static final double SPEED = 1.0;

    private final boolean escort;

    public FollowAction(boolean escort) {
        this.escort = escort;
    }

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        int distance = NavigationArguments.bounded(arguments, "distance", DEFAULT_DISTANCE, MIN_DISTANCE, MAX_DISTANCE);
        int steps = NavigationArguments.bounded(arguments, "steps", DEFAULT_STEPS, MIN_STEPS, MAX_STEPS);
        int radius = escort ? NavigationArguments.bounded(arguments, "radius", DEFAULT_RADIUS, MIN_RADIUS, MAX_RADIUS) : 0;
        Villager actor = context.actor();
        Entity leader = FollowTargets.resolve(context, arguments.get("target"));
        if (leader == null) {
            actor.getNavigation().stop();
            context.report().accept("Lost sight of " + arguments.get("target") + " near " + actor.blockPosition().toShortString());
            return Outcome.FAILURE;
        }
        if (escort) {
            LivingEntity threat = threatNear(context, leader, radius);
            if (threat != null) {
                ActionRegistry.get("attack").perform(context, Map.of("name", threat.getName().getString()));
                return Outcome.RUNNING;
            }
        }
        if (actor.distanceTo(leader) > distance) {
            if (!actor.getNavigation().moveTo(leader, SPEED)) {
                context.report().accept("No path to " + arguments.get("target") + " from " + actor.blockPosition().toShortString());
                return Outcome.FAILURE;
            }
        } else {
            actor.getNavigation().stop();
            actor.getLookControl().setLookAt(leader);
        }
        return context.actionTicks() < steps ? Outcome.RUNNING : Outcome.SUCCESS;
    }

    /** Nearest permitted, living hostile within radius of the escorted entity that the escort can see. */
    private static LivingEntity threatNear(ActionContext context, Entity leader, int radius) {
        Villager actor = context.actor();
        return context.level().getEntitiesOfClass(LivingEntity.class, leader.getBoundingBox().inflate(radius),
                e -> e != actor && e != leader && e.isAlive() && e.distanceTo(leader) <= radius
                    && context.mayAttack().test(e) && actor.hasLineOfSight(e))
            .stream().min(Comparator.comparingDouble(leader::distanceToSqr)).orElse(null);
    }
}
