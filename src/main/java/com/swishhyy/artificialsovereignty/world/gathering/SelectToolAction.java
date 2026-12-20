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
        int bestSlot = bestSlot(context, state);
        if (bestSlot < 0) {
            if (score(context, context.actor().getMainHandItem(), state) > 0) return Outcome.SUCCESS;
            context.report().accept("No suitable tool in inventory for " + BuiltInRegistries.BLOCK.getKey(state.getBlock()) + ".");
            return Outcome.FAILURE;
        }
        if (equip(context, bestSlot)) return Outcome.SUCCESS;
        context.report().accept("No inventory space to put away the held item.");
        return Outcome.FAILURE;
    }

    /** Takes the best tool for {@code state} from the inventory into the hand, as a player would; quiet when there is none. */
    public static void equipBest(ActionContext context, BlockState state) {
        int slot = bestSlot(context, state);
        if (slot >= 0) equip(context, slot);
    }

    /** Like a player, switches to a carried item that fits when the hand holds none; true when the hand now fits. */
    public static boolean hold(ActionContext context, java.util.function.Predicate<ItemStack> fits) {
        if (fits.test(context.actor().getMainHandItem())) return true;
        SimpleContainer inventory = context.actor().getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (!inventory.getItem(slot).isEmpty() && fits.test(inventory.getItem(slot))) return equip(context, slot);
        return false;
    }

    /** The inventory slot holding a better tool for {@code state} than the hand, or -1. */
    private static int bestSlot(ActionContext context, BlockState state) {
        SimpleContainer inventory = context.actor().getInventory();
        int bestSlot = -1;
        double bestScore = score(context, context.actor().getMainHandItem(), state);
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            double score = score(context, inventory.getItem(slot), state);
            if (score <= bestScore) continue;
            bestScore = score;
            bestSlot = slot;
        }
        return bestSlot;
    }

    private static boolean equip(ActionContext context, int slot) {
        SimpleContainer inventory = context.actor().getInventory();
        ItemStack held = context.actor().getMainHandItem();
        ItemStack tool = inventory.removeItem(slot, 1);
        if (!held.isEmpty() && !inventory.canAddItem(held)) {
            inventory.addItem(tool);
            return false;
        }
        context.actor().setItemSlot(EquipmentSlot.MAINHAND, tool);
        if (!held.isEmpty()) inventory.addItem(held);
        return true;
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
