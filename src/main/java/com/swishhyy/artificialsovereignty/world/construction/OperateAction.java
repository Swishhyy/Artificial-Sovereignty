package com.swishhyy.artificialsovereignty.world.construction;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gameevent.GameEvent;
import java.util.Map;
import java.util.Set;

/**
 * operate: flips a real lever, presses a button, or opens/closes a trapdoor, fence gate or door that
 * a hand could operate, from within reach. Redstone then behaves as vanilla does; nothing else is
 * powered or changed directly.
 */
public final class OperateAction implements WorldAction {
    private static final Set<String> OPERATIONS = Set.of("toggle", "on", "off", "press");

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        String operation = args.getOrDefault("operation", "toggle");
        if (!OPERATIONS.contains(operation)) throw new IllegalArgumentException("operation must be one of " + OPERATIONS);
        BlockPos pos = GatheringSupport.position(context, args);
        ServerLevel level = context.level();
        if (!GatheringSupport.loaded(level, pos) || !context.mayEdit().test(pos))
            return fail(context, "Cannot operate at " + pos.toShortString() + ": unloaded, outside the claim or protected.");
        BlockState state = level.getBlockState(pos);
        if (!operable(state)) return fail(context, "Nothing hand-operable at " + pos.toShortString() + " (lever, button, wooden trapdoor, fence gate or door).");
        if (state.getBlock() instanceof ButtonBlock != operation.equals("press"))
            return fail(context, "Buttons take operation=press; levers, trapdoors, gates and doors take toggle, on or off.");
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        context.actor().getNavigation().stop();
        if (state.getBlock() instanceof ButtonBlock && state.getValue(ButtonBlock.POWERED))
            return fail(context, "The button at " + pos.toShortString() + " is already pressed.");
        return operate(context, level, pos, state, operation) ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    private static boolean operable(BlockState state) {
        if (state.getBlock() instanceof DoorBlock door) return door.type().canOpenByHand();
        if (state.getBlock() instanceof TrapDoorBlock) return !state.is(Blocks.IRON_TRAPDOOR);
        return state.getBlock() instanceof LeverBlock || state.getBlock() instanceof ButtonBlock || state.getBlock() instanceof FenceGateBlock;
    }

    private static boolean operate(ActionContext context, ServerLevel level, BlockPos pos, BlockState state, String operation) {
        switch (state.getBlock()) {
            case ButtonBlock button -> {
                button.press(state, level, pos, null);
                level.gameEvent(context.actor(), GameEvent.BLOCK_ACTIVATE, pos);
                return true;
            }
            case LeverBlock lever -> {
                if (wanted(state, LeverBlock.POWERED, operation) != state.getValue(LeverBlock.POWERED)) lever.pull(state, level, pos, null);
                return true;
            }
            case DoorBlock door -> {
                BlockPos other = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.above();
                if (!GatheringSupport.loaded(level, other) || !context.mayEdit().test(other)) return false;
                door.setOpen(context.actor(), level, state, pos, wanted(state, DoorBlock.OPEN, operation));
                return true;
            }
            case TrapDoorBlock ignored -> {
                return open(context, level, pos, state, TrapDoorBlock.OPEN, operation, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundEvents.WOODEN_TRAPDOOR_CLOSE);
            }
            default -> {
                return open(context, level, pos, state, FenceGateBlock.OPEN, operation, SoundEvents.FENCE_GATE_OPEN, SoundEvents.FENCE_GATE_CLOSE);
            }
        }
    }

    private static boolean wanted(BlockState state, BooleanProperty property, String operation) {
        return switch (operation) {
            case "on" -> true;
            case "off" -> false;
            default -> !state.getValue(property);
        };
    }

    /** Opens or closes a trapdoor or fence gate in place, with the vanilla sound and game event. */
    private static boolean open(ActionContext context, ServerLevel level, BlockPos pos, BlockState state, BooleanProperty property,
                                String operation, SoundEvent openSound, SoundEvent closeSound) {
        boolean open = wanted(state, property, operation);
        if (open == state.getValue(property)) return true;
        if (!level.setBlock(pos, state.setValue(property, open), 10)) return false;
        level.playSound(null, pos, open ? openSound : closeSound, SoundSource.BLOCKS, 1, 1);
        level.gameEvent(context.actor(), open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
        return true;
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }
}
