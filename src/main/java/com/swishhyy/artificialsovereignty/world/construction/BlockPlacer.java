package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Places one single-block structure piece from the actor's real inventory, turned to the given facing.
 * Callers pass only single-block items (see {@link Sites#singleBlockItem}) so a lone half is never placed.
 */
public final class BlockPlacer {
    private BlockPlacer() {}

    public static Outcome place(ActionContext context, BlockPos pos, BlockItem item, String facing) {
        ServerLevel level = context.level();
        String where = pos.toShortString();
        if (!GatheringSupport.loaded(level, pos) || !context.mayEdit().test(pos))
            return fail(context, "Cannot build at " + where + ": unloaded, outside the claim or protected.");
        BlockState current = level.getBlockState(pos);
        if (!current.isAir() && !current.canBeReplaced()) return fail(context, "Position " + where + " is blocked by another block.");
        BlockState state = oriented(item, facing);
        String name = BuiltInRegistries.ITEM.getKey(item).toString();
        if (!state.canSurvive(level, pos)) return fail(context, name + " cannot stand at " + where + " (needs support).");
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        context.actor().getNavigation().stop();
        // Checked after walking, so a builder that stepped into the spot does not wall itself in.
        if (!level.isUnobstructed(state, pos, CollisionContext.empty())
            || !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty())
            return fail(context, "Something stands at " + where + "; not building inside it.");
        if (PhysicalInventory.count(context.actor().getInventory(), item) < 1) return fail(context, "Not carrying " + name + ".");
        if (!level.setBlock(pos, state, 3)) return Outcome.FAILURE;
        PhysicalInventory.take(context.actor().getInventory(), item, 1);
        return Outcome.SUCCESS;
    }

    /** The block's default state turned to a horizontal facing; blocks facing up or down by default keep that. */
    public static BlockState oriented(BlockItem item, String facing) {
        BlockState state = item.getBlock().defaultBlockState();
        Direction direction = Direction.byName(facing);
        if (direction == null) return state;
        state = state.trySetValue(BlockStateProperties.HORIZONTAL_FACING, direction);
        if (state.hasProperty(BlockStateProperties.FACING) && state.getValue(BlockStateProperties.FACING).getAxis().isHorizontal())
            state = state.setValue(BlockStateProperties.FACING, direction);
        return state;
    }

    /** Whether the oriented block would be supported at the position right now. */
    public static boolean canStand(ServerLevel level, BlockPos pos, BlockItem item, String facing) {
        return oriented(item, facing).canSurvive(level, pos);
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
