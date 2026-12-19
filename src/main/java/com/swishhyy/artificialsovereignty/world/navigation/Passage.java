package com.swishhyy.artificialsovereignty.world.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import java.util.Iterator;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Doors and fence gates a walking citizen opens itself, like vanilla villagers do, and closes behind
 * it. Only hand-operated wooden doors and gates, and only where the kingdom may edit.
 */
final class Passage {
    /** Opened passages are closed once the citizen is this far away and nobody stands in them. */
    private static final double CLOSE_DISTANCE_SQR = 2.5 * 2.5;
    /** Passages the citizen left this far behind without being able to close are no longer tracked. */
    private static final double FORGET_DISTANCE_SQR = 16 * 16;
    private static final int GATE_SEARCH = 2;
    /** Same flags vanilla uses when a player toggles a fence gate. */
    private static final int GATE_UPDATE = Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE;

    private Passage() {}

    /** Opens a closed wooden door on the path node just passed or about to be entered. */
    static void openAlongPath(ServerLevel level, Villager actor, Predicate<BlockPos> mayEdit, Set<BlockPos> opened) {
        Path path = actor.getNavigation().getPath();
        if (path == null || path.notStarted() || path.isDone()) return;
        for (Node node : new Node[] {path.getPreviousNode(), path.getNextNode()}) {
            BlockPos pos = node.asBlockPos();
            if (!level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof DoorBlock door && DoorBlock.isWoodenDoor(state) && !state.getValue(DoorBlock.OPEN)
                && mayEdit.test(pos)) {
                door.setOpen(actor, level, state, pos, true);
                opened.add(pos.immutable());
            }
        }
    }

    /** Opens the closed gate beside the citizen that lies most toward the goal. */
    static boolean openGateToward(ServerLevel level, Villager actor, BlockPos goal, Predicate<BlockPos> mayEdit, Set<BlockPos> opened) {
        BlockPos feet = actor.blockPosition();
        double headingX = goal.getX() - feet.getX(), headingZ = goal.getZ() - feet.getZ();
        BlockPos best = null;
        double bestAlignment = 0;
        for (BlockPos probe : BlockPos.betweenClosed(feet.offset(-GATE_SEARCH, 0, -GATE_SEARCH), feet.offset(GATE_SEARCH, 1, GATE_SEARCH))) {
            if (!level.hasChunkAt(probe)) continue;
            BlockState state = level.getBlockState(probe);
            if (!(state.getBlock() instanceof FenceGateBlock) || state.getValue(FenceGateBlock.OPEN)) continue;
            double alignment = (probe.getX() - feet.getX()) * headingX + (probe.getZ() - feet.getZ()) * headingZ;
            if (alignment > bestAlignment && mayEdit.test(probe)) {
                bestAlignment = alignment;
                best = probe.immutable();
            }
        }
        if (best == null) return false;
        level.setBlock(best, level.getBlockState(best).setValue(FenceGateBlock.OPEN, true), GATE_UPDATE);
        level.gameEvent(actor, GameEvent.BLOCK_OPEN, best);
        opened.add(best);
        return true;
    }

    /** Closes doors and gates this citizen opened once it has passed through them. */
    static void closeBehind(ServerLevel level, Villager actor, Set<BlockPos> opened) {
        for (Iterator<BlockPos> it = opened.iterator(); it.hasNext(); ) {
            BlockPos pos = it.next();
            double distance = actor.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
            if (!level.hasChunkAt(pos) || distance > FORGET_DISTANCE_SQR) {
                it.remove();
                continue;
            }
            if (distance < CLOSE_DISTANCE_SQR || !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty())
                continue;
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof DoorBlock door && state.getValue(DoorBlock.OPEN)) door.setOpen(actor, level, state, pos, false);
            else if (state.getBlock() instanceof FenceGateBlock && state.getValue(FenceGateBlock.OPEN)) {
                level.setBlock(pos, state.setValue(FenceGateBlock.OPEN, false), GATE_UPDATE);
                level.gameEvent(actor, GameEvent.BLOCK_CLOSE, pos);
            }
            it.remove();
        }
    }
}
