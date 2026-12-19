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
 * Two-part blocks (doors, beds, tall plants) are refused so a lone half is never left behind.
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
        Direction direction = Direction.byName(facing);
        BlockState state = item.getBlock().defaultBlockState();
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART))
            return fail(context, "Two-block items such as doors and beds are placed with place_block, not by projects.");
        if (direction != null) state = state.trySetValue(BlockStateProperties.HORIZONTAL_FACING, direction)
            .trySetValue(BlockStateProperties.FACING, direction);
        String name = BuiltInRegistries.ITEM.getKey(item).toString();
        if (!state.canSurvive(level, pos)) return fail(context, name + " cannot stand at " + where + " (needs support).");
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        // Checked after walking, so a builder that stepped into the spot does not wall itself in.
        if (!level.isUnobstructed(state, pos, CollisionContext.empty())
            || !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty())
            return fail(context, "Something stands at " + where + "; not building inside it.");
        if (PhysicalInventory.count(context.actor().getInventory(), item) < 1) return fail(context, "Not carrying " + name + ".");
        if (!level.setBlock(pos, state, 3)) return Outcome.FAILURE;
        PhysicalInventory.take(context.actor().getInventory(), item, 1);
        return Outcome.SUCCESS;
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
