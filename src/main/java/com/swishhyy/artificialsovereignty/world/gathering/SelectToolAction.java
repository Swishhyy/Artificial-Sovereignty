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
 * select_tool: holds the fastest suitable inventory tool for a block (Efficiency counted), preferring
 * tools that are not nearly broken. A tool is suitable if it can harvest a block that needs the
 * correct tool, or mines faster than a bare hand otherwise.
 */
public final class SelectToolAction implements WorldAction {
    private static final float HAND_SPEED = 1.0f;
    /** Larger than any tool speed, so a healthy tool always outranks a nearly broken one. */
    private static final double HEALTHY_BONUS = 1000;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        BlockState state = target(context, args);
        ItemStack held = context.actor().getMainHandItem();
        SimpleContainer inventory = context.actor().getInventory();
        int bestSlot = -1;
        double bestScore = score(context, held, state);
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            double score = score(context, inventory.getItem(slot), state);
            if (score <= bestScore) continue;
            bestScore = score;
            bestSlot = slot;
        }
        if (bestSlot < 0) {
            if (bestScore > 0) return Outcome.SUCCESS;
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

    /** 0 if unsuitable; otherwise effective speed, with any tool that is not nearly broken ranked above every one that is. */
    private static double score(ActionContext context, ItemStack stack, BlockState state) {
        if (!suitable(stack, state)) return 0;
        float speed = GatheringSupport.toolSpeed(context.level(), stack, state);
        return ToolWear.nearlyBroken(stack.getMaxDamage() - stack.getDamageValue(), stack.isDamageableItem()) ? speed : speed + HEALTHY_BONUS;
    }

    private static boolean suitable(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) return false;
        return state.requiresCorrectToolForDrops() ? stack.isCorrectToolForDrops(state) : stack.getDestroySpeed(state) > HAND_SPEED;
    }
}
