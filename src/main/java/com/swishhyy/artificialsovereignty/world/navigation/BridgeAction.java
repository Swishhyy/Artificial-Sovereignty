package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import net.minecraft.world.item.BlockItem;
import java.util.Map;

/**
 * "bridge": walk a straight, level line of blocks in a compass direction, placing a carried full block
 * under the next step wherever the floor is missing (air, water, plants). One block or one step per
 * attempt; refuses lava and anything it may not edit. Placed blocks are remembered for dismantle.
 */
public final class BridgeAction implements WorldAction {
    private static final double WALK_SPEED = 0.6;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        TemporaryBlocks.requireBuildingAllowed();
        Direction direction = Direction.byName(arguments.getOrDefault("direction", ""));
        if (direction == null || !direction.getAxis().isHorizontal()) throw new IllegalArgumentException("direction must be north, south, east or west");
        int length = NavigationArguments.bounded(arguments, "length", 1, 1, NavigationSettings.active().maxBridgeLength());
        BlockItem item = TemporaryBlocks.buildingItem(arguments.get("item"));
        Citizen actor = context.actor();
        NavigationRecord record = NavigationRecord.of(context.citizen());
        if (context.actionTicks() == 1) {
            record.bridgeTarget = null;
            record.bridgeSteps = 0;
        }
        if (record.bridgeSteps >= length) return Outcome.SUCCESS;
        if (record.bridgeTarget == null) record.bridgeTarget = actor.blockPosition().relative(direction);
        BlockPos target = record.bridgeTarget;
        if (actor.blockPosition().equals(target)) {
            record.bridgeTarget = null;
            return ++record.bridgeSteps >= length ? Outcome.SUCCESS : Outcome.RUNNING;
        }
        var level = context.level();
        String hazard = Terrain.hazard(level, target);
        if (hazard != null) return fail(context, "Bridge stopped at " + target.toShortString() + ": " + hazard);
        if (!level.getBlockState(target).getCollisionShape(level, target).isEmpty()
            || !level.getBlockState(target.above()).getCollisionShape(level, target.above()).isEmpty())
            return fail(context, "Bridge blocked at " + target.toShortString());
        BlockPos floor = target.below();
        if (!TemporaryBlocks.sturdyFloor(level, floor)) {
            if (!TemporaryBlocks.replaceable(level, floor)) return fail(context, "Cannot bridge over the block at " + floor.toShortString());
            String refusal = TemporaryBlocks.place(level, actor, context.mayEdit(), record, item, floor);
            return refusal == null ? Outcome.RUNNING : fail(context, "Bridge stopped: " + refusal);
        }
        actor.getNavigation().stop();
        actor.getMoveControl().setWantedPosition(target.getX() + .5, target.getY(), target.getZ() + .5, WALK_SPEED);
        return Outcome.RUNNING;
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        NavigationRecord.of(context.citizen()).bridgeTarget = null;
        return Outcome.FAILURE;
    }
}
