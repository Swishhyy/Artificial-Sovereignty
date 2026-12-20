package com.swishhyy.artificialsovereignty.world.retaliation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * entomb: player=Name, item=<carried block>. Walls in a visible player standing within 6 blocks: the four sides at
 * feet and head height and the block above the head, one carried block placed per step where there is air or
 * replaceable plants and the kingdom may edit. Blocks come from the actor's inventory (nothing is created). Succeeds
 * once every side is closed, counting one retaliation; fails if the player steps away or the blocks run out.
 */
public final class EntombAction implements WorldAction {
    static final double RANGE = 6;
    static final double REACH = 4.5;
    static final int STEP_TICKS = 4;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ServerPlayer player = Retaliation.target(context, args, "entomb", true);
        if (player == null) return Outcome.FAILURE;
        Item item = GatheringSupport.item(args.get("item"));
        if (!(item instanceof BlockItem blockItem)) throw new IllegalArgumentException("entomb needs item=<a block>, got " + args.get("item"));
        var actor = context.actor();
        if (actor.distanceTo(player) > RANGE || !actor.hasLineOfSight(player)) {
            context.report().accept("entomb: " + player.getName().getString() + " is not within " + (int) RANGE + " blocks in sight.");
            return Outcome.FAILURE;
        }
        List<BlockPos> open = new ArrayList<>();
        for (BlockPos pos : shell(player.blockPosition()))
            if (context.level().getBlockState(pos).canBeReplaced()) open.add(pos);
        if (open.isEmpty()) {
            Retaliation.completed(context, player, "walled in a player with " + item);
            return Outcome.SUCCESS;
        }
        if (context.actionTicks() % STEP_TICKS != 0) return Outcome.RUNNING;
        BlockPos next = open.getFirst();
        if (!context.mayEdit().test(next)) {
            context.report().accept("entomb: may not place blocks at " + next.toShortString() + " (protected or another claim).");
            return Outcome.FAILURE;
        }
        if (actor.distanceToSqr(next.getX() + 0.5, next.getY() + 0.5, next.getZ() + 0.5) > REACH * REACH)
            return actor.getNavigation().moveTo(player, 1.0) ? Outcome.RUNNING : Outcome.FAILURE;
        if (!PhysicalInventory.take(actor.getInventory(), item, 1)) {
            context.report().accept("entomb: ran out of " + item + ".");
            return Outcome.FAILURE;
        }
        context.level().setBlockAndUpdate(next, blockItem.getBlock().defaultBlockState());
        return Outcome.RUNNING;
    }

    /** Sides at feet and head height, then the block above the head. */
    static List<BlockPos> shell(BlockPos feet) {
        List<BlockPos> shell = new ArrayList<>();
        for (int height = 0; height < 2; height++)
            for (Direction side : Direction.Plane.HORIZONTAL) shell.add(feet.above(height).relative(side));
        shell.add(feet.above(2));
        return shell;
    }
}
