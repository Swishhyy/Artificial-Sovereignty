package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import java.util.Comparator;
import java.util.Map;

/**
 * barter_piglin: tosses one carried gold ingot to the nearest adult piglin that is free to take it. Vanilla piglin
 * AI picks it up, admires it and throws its own random barter loot, which the citizen gathers with collect_items.
 */
public final class BarterPiglinAction implements WorldAction {
    static final int DEFAULT_RADIUS = 8;
    static final int MAX_RADIUS = 16;
    /** Close enough for a gentle toss to land at the piglin's feet. */
    private static final double TOSS_RANGE = 3;
    private static final double TOSS_SPEED = 0.25;
    /** Ticks before anyone, including the thrower, may pick the ingot up; the piglin gets the first chance. */
    private static final int PICKUP_DELAY = 10;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        Citizen actor = context.actor();
        int radius = GatheringSupport.number(args, "radius", DEFAULT_RADIUS, 1, MAX_RADIUS);
        ItemStack gold = Portals.carried(actor, PiglinAi.BARTERING_ITEM);
        if (gold.isEmpty()) {
            context.report().accept("barter_piglin needs a gold_ingot in inventory.");
            return Outcome.FAILURE;
        }
        Piglin piglin = context.level().getEntitiesOfClass(Piglin.class, actor.getBoundingBox().inflate(radius),
                candidate -> candidate.isAlive() && !candidate.isBaby() && candidate.getOffhandItem().isEmpty() && actor.hasLineOfSight(candidate))
            .stream().min(Comparator.comparingDouble(actor::distanceToSqr)).orElse(null);
        if (piglin == null) {
            context.report().accept("barter_piglin: no visible adult piglin with empty hands within " + radius + " blocks.");
            return Outcome.FAILURE;
        }
        if (actor.distanceTo(piglin) > TOSS_RANGE) {
            return actor.getNavigation().moveTo(piglin, 0.9) ? Outcome.RUNNING : Outcome.FAILURE;
        }
        actor.getNavigation().stop();
        Vec3 toward = piglin.position().subtract(actor.position()).normalize().scale(TOSS_SPEED);
        ItemEntity ingot = new ItemEntity(context.level(), actor.getX(), actor.getEyeY() - 0.3, actor.getZ(), gold.copyWithCount(1),
            toward.x, 0.2, toward.z);
        ingot.setThrower(actor);
        ingot.setPickUpDelay(PICKUP_DELAY);
        context.level().addFreshEntity(ingot);
        gold.shrink(1);
        context.report().accept("Tossed a gold ingot to a piglin at " + piglin.blockPosition().toShortString()
            + "; its loot falls nearby after it admires the gold (collect_items).");
        return Outcome.SUCCESS;
    }
}
