package com.swishhyy.artificialsovereignty.world.gathering;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Map;

/**
 * select_tool: holds the fastest suitable inventory tool for a block. A tool is suitable if it can
 * harvest a block that needs the correct tool, or mines faster than a bare hand otherwise.
 */
public final class SelectToolAction implements WorldAction {
    private static final float HAND_SPEED = 1.0f;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        BlockState state = target(context, args);
        ItemStack held = context.actor().getMainHandItem();
        SimpleContainer inventory = context.actor().getInventory();
        int bestSlot = -1;
        float bestSpeed = suitable(held, state) ? held.getDestroySpeed(state) : 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!suitable(stack, state) || stack.getDestroySpeed(state) <= bestSpeed) continue;
            bestSpeed = stack.getDestroySpeed(state);
            bestSlot = slot;
        }
        if (bestSlot < 0) {
            if (bestSpeed > 0) return Outcome.SUCCESS;
            context.report().accept("No suitable tool in inventory for " + BuiltInRegistries.BLOCK.getKey(state.getBlock()) + ".");
            return Outcome.FAILURE;
        }
        ItemStack tool = inventory.removeItem(bestSlot, 1);
        if (!held.isEmpty() && !inventory.canAddItem(held)) {
            inventory.addItem(tool);
            context.report().accept("No inventory space to put away the held item.");
            return Outcome.FAILURE;
        }
        context.actor().setItemSlot(EquipmentSlot.MAINHAND, tool);
        if (!held.isEmpty()) inventory.addItem(held);
        return Outcome.SUCCESS;
    }

    private static BlockState target(ActionContext context, Map<String, String> args) {
        if (args.containsKey("block")) {
            Block block = BuiltInRegistries.BLOCK.getValue(GatheringSupport.id(args.get("block")));
            if (block == null || block == Blocks.AIR) throw new IllegalArgumentException("Unknown block");
            return block.defaultBlockState();
        }
        BlockPos pos = GatheringSupport.position(context, args);
        if (!GatheringSupport.loaded(context.level(), pos) || context.level().getBlockState(pos).isAir())
            throw new IllegalArgumentException("No block at target");
        return context.level().getBlockState(pos);
    }

    private static boolean suitable(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) return false;
        return state.requiresCorrectToolForDrops() ? stack.isCorrectToolForDrops(state) : stack.getDestroySpeed(state) > HAND_SPEED;
    }
}
