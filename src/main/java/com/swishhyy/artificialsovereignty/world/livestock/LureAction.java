package com.swishhyy.artificialsovereignty.world.livestock;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.farming.Livestock;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * lure: species, destination (remembered position or x,y,z), optional radius 2-16 (default 10). Holding
 * food the species eats in the main hand, walks to the destination while up to four such animals within
 * the radius follow, as they follow a player holding food. Succeeds at the destination with a follower
 * close by; fails when no animal is tempted. Animals in another kingdom's claim, pets and leashed animals are ignored.
 */
public final class LureAction implements WorldAction {
    static final int DEFAULT_RADIUS = 10;
    static final int MAX_FOLLOWERS = 4;
    private static final double FOLLOW_SPEED = 1.0;
    private static final double WALK_SPEED = 0.6;
    private static final double ARRIVAL = 2.5;
    private static final double FOLLOWER_CLOSE = 4;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        EntityType<?> species = Livestock.species(args);
        int radius = GatheringSupport.number(args, "radius", DEFAULT_RADIUS, 2, Livestock.MAX_RADIUS);
        BlockPos destination = GatheringSupport.position(context, args);
        var actor = context.actor();
        // Like a player, takes carried food this species follows into the hand.
        context.level().getEntitiesOfClass(Animal.class, actor.getBoundingBox().inflate(radius), animal -> animal.getType() == species)
            .stream().findFirst().ifPresent(sample -> com.swishhyy.artificialsovereignty.world.gathering.SelectToolAction.hold(context, sample::isFood));
        ItemStack bait = actor.getMainHandItem();
        List<Animal> followers = context.level().getEntitiesOfClass(Animal.class, actor.getBoundingBox().inflate(radius),
                animal -> animal.getType() == species && animal.isAlive() && !animal.isLeashed() && Livestock.unclaimed(animal)
                    && actor.distanceTo(animal) <= radius && animal.isFood(bait) && mayTake(context, animal.blockPosition()))
            .stream().sorted(Comparator.comparingDouble(actor::distanceToSqr)).limit(MAX_FOLLOWERS).toList();
        if (followers.isEmpty()) {
            context.report().accept("lure found no " + species.getDescription().getString() + " within " + radius
                + " blocks that wants the held " + bait.getHoverName().getString() + ".");
            return Outcome.FAILURE;
        }
        for (Animal animal : followers) {
            animal.getLookControl().setLookAt(actor, animal.getMaxHeadYRot(), animal.getMaxHeadXRot());
            animal.getNavigation().moveTo(actor, FOLLOW_SPEED);
        }
        if (GatheringSupport.near(context, destination, ARRIVAL))
            return actor.distanceTo(followers.getFirst()) <= FOLLOWER_CLOSE ? Outcome.SUCCESS : Outcome.RUNNING;
        if (!GatheringSupport.loaded(context.level(), destination) || !GatheringSupport.near(context, destination, 64)) return Outcome.FAILURE;
        // Wait for stragglers instead of outrunning them.
        if (actor.distanceTo(followers.getFirst()) > FOLLOWER_CLOSE) {
            actor.getNavigation().stop();
            return Outcome.RUNNING;
        }
        return actor.getNavigation().moveTo(destination.getX() + .5, destination.getY(), destination.getZ() + .5, WALK_SPEED)
            ? Outcome.RUNNING : Outcome.FAILURE;
    }

    /** Unclaimed, unprotected land or the kingdom's own claim; never another kingdom's animals. */
    static boolean mayTake(ActionContext context, BlockPos pos) {
        if (SovereigntyGame.protectedAt(context.level(), pos)) return false;
        String owner = SovereigntyGame.claimOwnerAt(context.level(), pos);
        return owner == null || owner.equals(context.kingId());
    }
}
