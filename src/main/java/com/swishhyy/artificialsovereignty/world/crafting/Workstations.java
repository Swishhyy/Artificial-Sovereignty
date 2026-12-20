package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.economy.ContainerStock;
import com.swishhyy.artificialsovereignty.economy.ItemExchange;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Map;
import java.util.function.Predicate;

/** Shared checks for station primitives: the citizen must stand at the station and carry real inputs. */
final class Workstations {
    /** Same reach as the crafting-table check in the core craft primitive. */
    private static final int HORIZONTAL_REACH = 3;
    private static final int VERTICAL_REACH = 2;

    private Workstations() {}

    static boolean nearby(ActionContext context, Block station) {
        return find(context, state -> state.is(station)) != null;
    }

    /** How far a citizen will walk to a station it does not stand at, like a player going to the table. */
    public static final int WALK_REACH = WorkstationReach.WALK;

    /**
     * SUCCESS when the station is within reach, RUNNING while walking to the nearest one within {@value #WALK_REACH}
     * blocks, FAILURE with a reason when there is none: like a player, a citizen cannot use a station that is not there.
     */
    static com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome reach(ActionContext context, Block station) {
        if (nearby(context, station)) return com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome.SUCCESS;
        BlockPos center = context.actor().blockPosition();
        BlockPos nearest = null;
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-WALK_REACH, -4, -WALK_REACH), center.offset(WALK_REACH, 4, WALK_REACH)))
            if (context.level().hasChunkAt(probe) && context.level().getBlockState(probe).is(station)
                && (nearest == null || probe.distSqr(center) < nearest.distSqr(center))) nearest = probe.immutable();
        String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(station).getPath();
        if (nearest == null) {
            context.report().accept("This needs a " + name + " within " + WALK_REACH + " blocks, as for a player; craft one and place it with place_block, or work next to one.");
            return com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome.FAILURE;
        }
        return com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport.approach(context, nearest, HORIZONTAL_REACH);
    }

    /** Nearest loaded block within reach whose state passes {@code station}, or null. */
    static BlockPos find(ActionContext context, Predicate<BlockState> station) {
        BlockPos center = context.actor().blockPosition();
        var level = context.level();
        BlockPos nearest = null;
        for (BlockPos probe : BlockPos.betweenClosed(center.offset(-HORIZONTAL_REACH, -VERTICAL_REACH, -HORIZONTAL_REACH),
                center.offset(HORIZONTAL_REACH, VERTICAL_REACH, HORIZONTAL_REACH)))
            if (level.hasChunkAt(probe) && station.test(level.getBlockState(probe))
                && (nearest == null || probe.distSqr(center) < nearest.distSqr(center))) nearest = probe.immutable();
        return nearest;
    }

    /** Like {@link #find} but also requires edit rights, for stations whose block state the primitive changes. */
    static BlockPos findEditable(ActionContext context, Predicate<BlockState> station) {
        BlockPos pos = find(context, station);
        return pos != null && context.mayEdit().test(pos) ? pos : null;
    }

    /** True when the result is a plain stack, which is all physical inventory accounting moves. */
    static boolean ordinary(ItemStack stack) {
        return !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, new ItemStack(stack.getItem()));
    }

    /** Consumes every input and stores the output atomically, or changes nothing. */
    static boolean exchange(Container inventory, Map<Item, Integer> inputs, ItemStack output) {
        return ItemExchange.exchange(new ContainerStock(inventory), inputs, output.getItem(), output.getCount());
    }
}
