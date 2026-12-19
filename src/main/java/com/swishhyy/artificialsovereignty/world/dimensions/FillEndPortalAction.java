package com.swishhyy.artificialsovereignty.world.dimensions;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Map;

/**
 * fill_end_portal: sets one carried eye of ender into an empty end portal frame through vanilla's own eye-use
 * code, which opens the portal when the ring is complete. One frame per run; loop the state for a whole ring.
 */
public final class FillEndPortalAction implements WorldAction {
    static final int DEFAULT_RADIUS = 6;
    static final int MAX_RADIUS = 8;
    /** Distance from a filled frame within which the opened portal's blocks are looked for. */
    private static final int PORTAL_SEARCH = 4;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ServerLevel level = context.level();
        BlockPos frame = locate(context, args);
        if (frame == null) return Outcome.FAILURE;
        if (!context.mayEdit().test(frame)) {
            context.report().accept("fill_end_portal: may not edit the frame at " + frame.toShortString() + ".");
            return Outcome.FAILURE;
        }
        ItemStack eye = Portals.carried(context.actor(), Items.ENDER_EYE);
        if (eye.isEmpty()) {
            context.report().accept("fill_end_portal needs an ender_eye in inventory.");
            return Outcome.FAILURE;
        }
        Outcome reach = GatheringSupport.approach(context, frame, GatheringSupport.REACH);
        if (reach != Outcome.SUCCESS) return reach;
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(frame), Direction.UP, frame, false);
        // Vanilla's EnderEyeItem#useOn neither needs nor reads a player for a frame; the anonymous subclass reaches its level constructor.
        var use = Items.ENDER_EYE.useOn(new UseOnContext(level, null, InteractionHand.MAIN_HAND, eye, hit) {});
        if (!use.consumesAction()) {
            context.report().accept("fill_end_portal: the frame at " + frame.toShortString() + " did not take the eye.");
            return Outcome.FAILURE;
        }
        BlockPos portal = endPortalNear(level, frame);
        if (portal != null) {
            Portals.sighted(context, portal);
            context.report().accept("End portal opened beside " + frame.toShortString() + ".");
        } else context.report().accept("Set an eye of ender into the frame at " + frame.toShortString() + ".");
        return Outcome.SUCCESS;
    }

    /** Explicit or remembered frame position, else the nearest loaded empty frame within the radius. */
    private static BlockPos locate(ActionContext context, Map<String, String> args) {
        ServerLevel level = context.level();
        if (args.containsKey("x") || Boolean.parseBoolean(args.get("remembered"))) {
            BlockPos pos = GatheringSupport.position(context, args);
            if (!Portals.withinSight(context, pos, "fill_end_portal")) return null;
            if (emptyFrame(level, pos)) return pos;
            context.report().accept("fill_end_portal: no empty end portal frame at " + pos.toShortString() + ".");
            return null;
        }
        int radius = GatheringSupport.number(args, "radius", DEFAULT_RADIUS, 1, MAX_RADIUS);
        BlockPos origin = context.actor().blockPosition();
        BlockPos best = null;
        for (BlockPos probe : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius)))
            if (emptyFrame(level, probe) && (best == null || probe.distSqr(origin) < best.distSqr(origin))) best = probe.immutable();
        if (best == null) context.report().accept("fill_end_portal: no empty end portal frame within " + radius + " blocks.");
        return best;
    }

    private static boolean emptyFrame(ServerLevel level, BlockPos pos) {
        if (!GatheringSupport.loaded(level, pos)) return false;
        var state = level.getBlockState(pos);
        return state.is(Blocks.END_PORTAL_FRAME) && !state.getValue(EndPortalFrameBlock.HAS_EYE);
    }

    private static BlockPos endPortalNear(ServerLevel level, BlockPos frame) {
        for (BlockPos probe : BlockPos.betweenClosed(frame.offset(-PORTAL_SEARCH, -1, -PORTAL_SEARCH), frame.offset(PORTAL_SEARCH, 1, PORTAL_SEARCH)))
            if (GatheringSupport.loaded(level, probe) && level.getBlockState(probe).is(Blocks.END_PORTAL)) return probe.immutable();
        return null;
    }
}
