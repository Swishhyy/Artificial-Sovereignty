package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.Comparator;
import java.util.Map;

/**
 * "dismantle": takes down bridge and scaffold blocks this citizen placed, from where it stands, one paced
 * block per attempt with survival breaking time and real drops. Standing on its own scaffold it breaks
 * the block underfoot and drops one block at a time. Blocks out of reach stay remembered for later.
 */
public final class DismantleAction implements WorldAction {
    private static final double REACH = 4.5;
    /** Blocks farther than this make no sense to report as "left behind here". */
    private static final double NEARBY = 16;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        ServerLevel level = context.level();
        NavigationRecord record = NavigationRecord.of(context.citizen());
        if (!Terrain.dimension(level).equals(record.temporaryDimension)) return Outcome.SUCCESS;
        // Blocks that were broken or replaced by someone else are no longer this citizen's to take.
        record.temporaryBlocks.removeIf(t -> level.hasChunkAt(BlockPos.of(t.pos)) && !t.block.equals(blockId(level, BlockPos.of(t.pos))));
        NavigationRecord.TemporaryBlock next = underfoot(context, record);
        if (next == null) next = farthestReachable(context, record);
        if (next == null) {
            long left = record.temporaryBlocks.stream().filter(t -> context.actor().position().closerThan(Vec3.atCenterOf(BlockPos.of(t.pos)), NEARBY)).count();
            if (left > 0) context.report().accept(left + " temporary blocks are out of reach from " + context.actor().blockPosition().toShortString());
            return Outcome.SUCCESS;
        }
        BlockPos pos = BlockPos.of(next.pos);
        if (!context.mayEdit().test(pos)) {
            record.temporaryBlocks.remove(next);
            context.report().accept("May no longer edit " + pos.toShortString() + "; left the block standing");
            return Outcome.RUNNING;
        }
        BlockState state = level.getBlockState(pos);
        if (state.requiresCorrectToolForDrops() && !context.actor().getMainHandItem().isCorrectToolForDrops(state)) {
            context.report().accept("Hold a tool that harvests " + next.block + " to take it down without losing it");
            return Outcome.FAILURE;
        }
        var citizen = context.citizen();
        if (citizen.breakingBlock == null || citizen.breakingBlock != next.pos) {
            citizen.breakingBlock = next.pos;
            citizen.breakingAttempts = 0;
        }
        if (++citizen.breakingAttempts < GatheringSupport.breakAttempts(context, state, pos)) return Outcome.RUNNING;
        citizen.breakingBlock = null;
        if (!GatheringSupport.breakAndCollect(context, pos)) return Outcome.FAILURE;
        record.temporaryBlocks.remove(next);
        // Each block is its own paced unit of work, so a tall column is not cut short by the attempt cap.
        citizen.actionTicks = 0;
        return Outcome.RUNNING;
    }

    /** The scaffold block under the feet, when the block below it will catch the one-block drop. */
    private static NavigationRecord.TemporaryBlock underfoot(ActionContext context, NavigationRecord record) {
        BlockPos below = context.actor().blockPosition().below();
        if (!TemporaryBlocks.sturdyFloor(context.level(), below.below())) return null;
        return record.temporaryBlocks.stream().filter(t -> t.pos == below.asLong()).findFirst().orElse(null);
    }

    /** The farthest remembered block within reach that nobody stands on, never the one underfoot. */
    private static NavigationRecord.TemporaryBlock farthestReachable(ActionContext context, NavigationRecord record) {
        var actor = context.actor();
        long underfoot = actor.blockPosition().below().asLong();
        return record.temporaryBlocks.stream()
            .filter(t -> t.pos != underfoot && context.level().hasChunkAt(BlockPos.of(t.pos))
                && actor.position().closerThan(Vec3.atCenterOf(BlockPos.of(t.pos)), REACH)
                && context.level().getEntitiesOfClass(LivingEntity.class, new AABB(BlockPos.of(t.pos).above()), LivingEntity::isAlive).isEmpty())
            .max(Comparator.comparingDouble(t -> actor.position().distanceToSqr(Vec3.atCenterOf(BlockPos.of(t.pos)))))
            .orElse(null);
    }

    private static String blockId(ServerLevel level, BlockPos pos) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
    }
}
