package com.swishhyy.artificialsovereignty.world.farming;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.Map;

/**
 * use_bucket operation=fill|empty at a remembered position or x,y,z. Fill scoops a water source into
 * one empty inventory bucket; empty pours one carried water bucket into a free (or waterloggable)
 * block, using vanilla bucket rules (water evaporates in the nether). Lava is never handled.
 */
public final class UseBucketAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        String operation = args.get("operation");
        if (!"fill".equals(operation) && !"empty".equals(operation)) throw new IllegalArgumentException("use_bucket operation must be fill or empty");
        BlockPos pos = GatheringSupport.position(context, args);
        ServerLevel level = context.level();
        if (!GatheringSupport.loaded(level, pos) || !context.mayEdit().test(pos)) return Outcome.FAILURE;
        SimpleContainer inventory = context.actor().getInventory();
        boolean fill = operation.equals("fill");
        if (fill ? PhysicalInventory.count(inventory, Items.BUCKET) < 1 : PhysicalInventory.count(inventory, Items.WATER_BUCKET) < 1) {
            context.report().accept("use_bucket " + operation + " needs " + (fill ? "an empty bucket" : "a water bucket") + " in inventory.");
            return Outcome.FAILURE;
        }
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        return fill ? fill(context, level, pos, inventory) : empty(context, level, pos, inventory);
    }

    private static Outcome fill(ActionContext context, ServerLevel level, BlockPos pos, SimpleContainer inventory) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof LiquidBlock liquid) || !state.getFluidState().is(FluidTags.WATER) || !state.getFluidState().isSource())
            return Outcome.FAILURE;
        ItemStack filled = liquid.pickupBlock(context.actor(), level, pos, state);
        if (filled.isEmpty()) return Outcome.FAILURE;
        liquid.getPickupSound().ifPresent(sound -> context.actor().playSound(sound, 1.0f, 1.0f));
        PhysicalInventory.take(inventory, Items.BUCKET, 1);
        GatheringSupport.giveOrDrop(context, List.of(filled));
        return Outcome.SUCCESS;
    }

    private static Outcome empty(ActionContext context, ServerLevel level, BlockPos pos, SimpleContainer inventory) {
        if (!(Items.WATER_BUCKET instanceof BucketItem bucket)) throw new IllegalStateException("water_bucket is not a bucket");
        if (!bucket.emptyContents(context.actor(), level, pos, null)) return Outcome.FAILURE;
        PhysicalInventory.take(inventory, Items.WATER_BUCKET, 1);
        GatheringSupport.giveOrDrop(context, List.of(new ItemStack(Items.BUCKET)));
        return Outcome.SUCCESS;
    }
}
