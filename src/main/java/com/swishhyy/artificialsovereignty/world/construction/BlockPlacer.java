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
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Places one structure piece from the actor's real inventory, turned to the given facing. Doors and
 * beds are placed with both halves for one item (see {@link Sites#projectItem}); other two-part blocks
 * are never passed here. Gravity blocks need a non-free block below, and placements that would block
 * a door, a bed's last free side or a creature's way out are refused.
 */
public final class BlockPlacer {
    private BlockPlacer() {}

    public static Outcome place(ActionContext context, BlockPos pos, BlockItem item, String facing) {
        ServerLevel level = context.level();
        String where = pos.toShortString();
        if (!GatheringSupport.loaded(level, pos) || !context.mayEdit().test(pos))
            return fail(context, "Cannot build at " + where + ": unloaded, outside the claim or protected.");
        if (!replaceable(level, pos)) return fail(context, "Position " + where + " is blocked by another block.");
        BlockState state = oriented(item, facing);
        BlockPos second = secondHalf(state, pos);
        if (second != null && (!GatheringSupport.loaded(level, second) || !context.mayEdit().test(second) || !replaceable(level, second)))
            return fail(context, "No room at " + (second.toShortString()) + " for the other half of the block at " + where + ".");
        String name = BuiltInRegistries.ITEM.getKey(item).toString();
        if (!canStand(level, pos, item, facing)) return fail(context, name + " cannot stand at " + where + " (needs support).");
        String footing = com.swishhyy.artificialsovereignty.world.housing.Footing.problem(level, pos, state, second);
        if (footing != null) return fail(context, name + " should not go at " + where + ": " + footing + ". Use stone, dirt or planks.");
        String exits = ExitGuard.structureProblem(level, pos, state, second);
        if (exits != null) return fail(context, exits);
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        context.actor().getNavigation().stop();
        // Checked after walking, so a builder that stepped into the spot does not wall itself in.
        if (occupied(level, state, pos) || (second != null && occupied(level, state, second)))
            return fail(context, "Something stands at " + where + "; not building inside it.");
        String creatures = ExitGuard.creatureProblem(level, pos, state, second);
        if (creatures != null) return fail(context, creatures);
        if (PhysicalInventory.count(context.actor().getInventory(), item) < 1) return fail(context, "Not carrying " + name + ".");
        if (!set(level, pos, state, second)) return Outcome.FAILURE;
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
        BlockState state = oriented(item, facing);
        if (!state.canSurvive(level, pos)) return false;
        if (state.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(pos.below()))) return false;
        BlockPos second = secondHalf(state, pos);
        // Beds need solid ground under both halves, as place_block requires.
        return !(state.getBlock() instanceof BedBlock) || (level.getBlockState(pos.below()).isSolid()
            && GatheringSupport.loaded(level, second.below()) && level.getBlockState(second.below()).isSolid());
    }

    /** The other cell a door (above) or bed (towards its facing) occupies, or null for single blocks. */
    public static BlockPos secondHalf(BlockState state, BlockPos pos) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return pos.above();
        if (state.hasProperty(BlockStateProperties.BED_PART)) return pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
        return null;
    }

    static boolean replaceable(ServerLevel level, BlockPos pos) {
        BlockState current = level.getBlockState(pos);
        return current.isAir() || current.canBeReplaced();
    }

    private static boolean occupied(ServerLevel level, BlockState state, BlockPos pos) {
        return !level.isUnobstructed(state, pos, CollisionContext.empty())
            || !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty();
    }

    /** Sets one block, or both halves of a door or bed, undoing the first half if the second fails. */
    private static boolean set(ServerLevel level, BlockPos pos, BlockState state, BlockPos second) {
        if (second == null) return level.setBlock(pos, state, 3);
        BlockState first = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
            ? state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER) : state.setValue(BlockStateProperties.BED_PART, BedPart.FOOT);
        BlockState other = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
            ? first.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER) : first.setValue(BlockStateProperties.BED_PART, BedPart.HEAD);
        if (!level.setBlock(pos, first, 2)) return false;
        if (level.setBlock(second, other, 3)) return true;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        return false;
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
