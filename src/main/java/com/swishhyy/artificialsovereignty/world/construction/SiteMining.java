package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import java.util.List;

/**
 * Paced survival mining for site work (clearing, demolition, excavation, scaffold removal): walks into
 * reach, spends the vanilla break time for the held tool, then breaks the block and gives the actor its
 * real drops. Containers and other block entities are never broken, except beds, which are broken at
 * their head half so the bed item drops.
 */
public final class SiteMining {
    /** Longest a single block may take with the held tool before the action gives up, in attempts. */
    static final int MAX_ATTEMPTS = 60;

    private SiteMining() {}

    /** Whether site work may break this block at all: loaded, editable, breakable and not a container. */
    public static boolean mineable(ActionContext context, BlockPos pos) {
        ServerLevel level = context.level();
        if (!GatheringSupport.loaded(level, pos) || !context.mayEdit().test(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() && state.canBeReplaced() || state.getDestroySpeed(level, pos) < 0) return false;
        return level.getBlockEntity(pos) == null || state.getBlock() instanceof BedBlock;
    }

    /** One paced mining step: RUNNING while walking or breaking, SUCCESS once the block is gone, FAILURE with a report. */
    public static Outcome step(ActionContext context, BlockPos pos) {
        ServerLevel level = context.level();
        if (!mineable(context, pos)) return fail(context, "Cannot break the block at " + pos.toShortString() + ".");
        BlockState state = level.getBlockState(pos);
        String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        ItemStack tool = context.actor().getMainHandItem();
        if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state))
            return fail(context, "Breaking " + name + " at " + pos.toShortString() + " needs a suitable tool in hand (select_tool).");
        if (lavaBeside(level, pos)) return fail(context, "Not breaking " + name + " at " + pos.toShortString() + ": lava is next to it.");
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        context.actor().getNavigation().stop();
        int needed = GatheringSupport.breakAttempts(context, state, pos);
        if (needed > MAX_ATTEMPTS) return fail(context, "Breaking " + name + " is too slow with the held tool.");
        CitizenState citizen = context.citizen();
        if (citizen.breakingBlock == null || citizen.breakingBlock != pos.asLong()) {
            citizen.breakingBlock = pos.asLong();
            citizen.breakingAttempts = 0;
        }
        if (++citizen.breakingAttempts < needed) return Outcome.RUNNING;
        citizen.breakingBlock = null;
        if (!breakBlock(context, pos, state)) return fail(context, "Could not break " + name + " at " + pos.toShortString() + ".");
        // Each block is its own paced unit of work; the action-attempt limit applies per block.
        citizen.actionTicks = 0;
        return Outcome.SUCCESS;
    }

    private static boolean breakBlock(ActionContext context, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof BedBlock)) return GatheringSupport.breakAndCollect(context, pos);
        ServerLevel level = context.level();
        BlockPos head = state.getValue(BedBlock.PART) == BedPart.HEAD ? pos
            : pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
        BlockState headState = level.getBlockState(head);
        if (!(headState.getBlock() instanceof BedBlock) || !context.mayEdit().test(head)) return false;
        List<ItemStack> drops = Block.getDrops(headState, level, head, level.getBlockEntity(head), context.actor(), context.actor().getMainHandItem());
        if (!level.destroyBlock(head, false, context.actor())) return false;
        GatheringSupport.giveOrDrop(context, drops);
        if (headState.getDestroySpeed(level, head) > 0) context.actor().getMainHandItem().hurtAndBreak(1, context.actor(), EquipmentSlot.MAINHAND);
        return true;
    }

    private static boolean lavaBeside(ServerLevel level, BlockPos pos) {
        for (var side : net.minecraft.core.Direction.values()) {
            BlockPos near = pos.relative(side);
            if (GatheringSupport.loaded(level, near) && level.getFluidState(near).is(FluidTags.LAVA)) return true;
        }
        return false;
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
