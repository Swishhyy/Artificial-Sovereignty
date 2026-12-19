package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.construction.ExitRules;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

/**
 * Refuses solid placements that would block a door's way through, leave a bed with no free side to
 * step out to, or shut a creature in. Non-colliding blocks (torches, carpets, plates) and doors pass.
 */
final class ExitGuard {
    private ExitGuard() {}

    /** Why placing these cells would block an exit, or null when it is fine. Reads only loaded blocks. */
    static String structureProblem(ServerLevel level, BlockPos pos, BlockState state, BlockPos second) {
        if (!blocksMovement(level, pos, state)) return null;
        ExitRules.Space after = space(level, pos, second);
        for (Direction side : Direction.Plane.HORIZONTAL)
            for (BlockPos neighbour : new BlockPos[] {pos.relative(side), pos.below().relative(side)}) {
                if (!GatheringSupport.loaded(level, neighbour)) continue;
                BlockState near = level.getBlockState(neighbour);
                if (near.getBlock() instanceof DoorBlock && near.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                    && near.getValue(DoorBlock.FACING).getAxis() == side.getAxis())
                    return "Placing at " + pos.toShortString() + " would block the door at " + neighbour.toShortString() + ".";
                if (near.getBlock() instanceof BedBlock && !bedCanBeLeft(after, neighbour, near))
                    return "Placing at " + pos.toShortString() + " would leave the bed at " + neighbour.toShortString() + " without a free side.";
            }
        return null;
    }

    /** Why the placement would shut in a creature standing beside it now, or null. */
    static String creatureProblem(ServerLevel level, BlockPos pos, BlockState state, BlockPos second) {
        if (!blocksMovement(level, pos, state)) return null;
        ExitRules.Space after = space(level, pos, second);
        for (LivingEntity creature : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(1, 1, 1), LivingEntity::isAlive)) {
            BlockPos feet = creature.blockPosition();
            if (!ExitRules.hasExit(after, feet.getX(), feet.getY(), feet.getZ()) && ExitRules.hasExit(space(level, null, null), feet.getX(), feet.getY(), feet.getZ()))
                return "Placing at " + pos.toShortString() + " would shut in " + creature.getName().getString() + ".";
        }
        return null;
    }

    private static boolean blocksMovement(ServerLevel level, BlockPos pos, BlockState state) {
        return !(state.getBlock() instanceof DoorBlock) && !state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean bedCanBeLeft(ExitRules.Space space, BlockPos bed, BlockState state) {
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        BlockPos other = state.getValue(BedBlock.PART) == BedPart.FOOT ? bed.relative(facing) : bed.relative(facing.getOpposite());
        return ExitRules.hasExit(space, bed.getX(), bed.getY(), bed.getZ()) || ExitRules.hasExit(space, other.getX(), other.getY(), other.getZ());
    }

    /** Collision-free cells of the loaded world, with the new block (and its second half) counted as solid. */
    private static ExitRules.Space space(ServerLevel level, BlockPos pos, BlockPos second) {
        return (x, y, z) -> {
            BlockPos cell = new BlockPos(x, y, z);
            if (cell.equals(pos) || cell.equals(second) || !GatheringSupport.loaded(level, cell)) return false;
            return level.getBlockState(cell).getCollisionShape(level, cell).isEmpty();
        };
    }
}
