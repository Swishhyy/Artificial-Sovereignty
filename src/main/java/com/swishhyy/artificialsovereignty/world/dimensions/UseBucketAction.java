package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Map;

/**
 * use_bucket: fills a carried empty bucket from a fluid source block, or pours a carried filled bucket, through
 * vanilla's bucket code (so water evaporates in the nether and flowing water over lava makes obsidian as usual).
 */
public final class UseBucketAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ServerLevel level = context.level();
        BlockPos pos = GatheringSupport.position(context, args);
        String operation = args.getOrDefault("operation", "");
        if (!operation.equals("fill") && !operation.equals("empty"))
            throw new IllegalArgumentException("use_bucket operation must be fill or empty");
        if (!Portals.withinSight(context, pos, "use_bucket")) return Outcome.FAILURE;
        if (!GatheringSupport.loaded(level, pos) || !context.mayEdit().test(pos)) {
            context.report().accept("use_bucket: may not edit " + pos.toShortString() + ".");
            return Outcome.FAILURE;
        }
        Outcome reach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (reach != Outcome.SUCCESS) return reach;
        return operation.equals("fill") ? fill(context, level, pos) : empty(context, level, pos, args);
    }

    private static Outcome fill(ActionContext context, ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (!state.getFluidState().isSource() || !(state.getBlock() instanceof BucketPickup pickup)) {
            context.report().accept("use_bucket: no fluid source at " + pos.toShortString() + ".");
            return Outcome.FAILURE;
        }
        if (PhysicalInventory.count(context.actor().getInventory(), Items.BUCKET) == 0) {
            context.report().accept("use_bucket fill needs an empty bucket in inventory.");
            return Outcome.FAILURE;
        }
        ItemStack filled = pickup.pickupBlock(context.actor(), level, pos, state);
        if (filled.isEmpty()) {
            context.report().accept("use_bucket: the fluid at " + pos.toShortString() + " cannot be picked up.");
            return Outcome.FAILURE;
        }
        PhysicalInventory.take(context.actor().getInventory(), Items.BUCKET, 1);
        pickup.getPickupSound().ifPresent(sound -> level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0f, 1.0f));
        GatheringSupport.giveOrDrop(context, List.of(filled));
        context.report().accept("Filled a bucket at " + pos.toShortString() + ".");
        return Outcome.SUCCESS;
    }

    private static Outcome empty(ActionContext context, ServerLevel level, BlockPos pos, Map<String, String> args) {
        var item = GatheringSupport.item(args.getOrDefault("item", "water_bucket"));
        if (!(item instanceof BucketItem bucket) || bucket.getContent() == Fluids.EMPTY)
            throw new IllegalArgumentException("use_bucket empty needs a filled bucket item such as water_bucket or lava_bucket");
        ItemStack carried = Portals.carried(context.actor(), item);
        if (carried.isEmpty()) {
            context.report().accept("use_bucket empty needs a carried " + args.getOrDefault("item", "water_bucket") + ".");
            return Outcome.FAILURE;
        }
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        if (!bucket.emptyContents(context.actor(), level, pos, hit)) {
            context.report().accept("use_bucket: cannot pour at " + pos.toShortString() + ".");
            return Outcome.FAILURE;
        }
        bucket.checkExtraContent(context.actor(), level, carried, pos);
        carried.shrink(1);
        GatheringSupport.giveOrDrop(context, List.of(new ItemStack(Items.BUCKET)));
        context.report().accept("Poured " + args.getOrDefault("item", "water_bucket") + " at " + pos.toShortString() + ".");
        return Outcome.SUCCESS;
    }
}
