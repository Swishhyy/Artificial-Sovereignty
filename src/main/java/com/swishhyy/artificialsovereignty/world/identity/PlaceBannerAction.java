package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.identity.BannerDesign;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import java.util.Map;

/**
 * place_banner: sets up one carried banner at x,y,z (or the remembered block) through vanilla's own block
 * placement, so its patterns go onto the placed banner. Standing on a floor, else hung on an adjacent wall.
 * Uses the kingdom's finished identity banner when it has one, unless any=true.
 */
public final class PlaceBannerAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        BlockPos pos = GatheringSupport.position(context, args);
        if (!BannerItems.withinSight(context, pos, "place_banner")) return Outcome.FAILURE;
        if (!GatheringSupport.loaded(context.level(), pos) || !context.mayEdit().test(pos)) {
            context.report().accept("place_banner: may not edit " + pos.toShortString() + ".");
            return Outcome.FAILURE;
        }
        var identity = context.kingdom().identity;
        BannerDesign design = identity == null || Boolean.parseBoolean(args.get("any")) ? null : identity.banner;
        // The banners a King spawned with keep counting as the kingdom's after it designs its own.
        BannerDesign starting = com.swishhyy.artificialsovereignty.identity.KingdomBanner.fromColors(context.kingId(), identity);
        ItemStack banner = BannerItems.carried(context, stack -> design == null || matches(design, stack) || matches(starting, stack));
        if (banner.isEmpty()) {
            context.report().accept("place_banner needs a carried " + (design == null ? "banner" : design.toString()) + ".");
            return Outcome.FAILURE;
        }
        Outcome reach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (reach != Outcome.SUCCESS) return reach;
        // The dispenser's player-less placement path; it spends one item from this real stack.
        var placed = ((BlockItem) banner.getItem()).place(new DirectionalPlaceContext(context.level(), pos, Direction.DOWN, banner, Direction.UP));
        if (!placed.consumesAction()) {
            context.report().accept("place_banner: no room at " + pos.toShortString() + " (needs free space over a floor or beside a wall).");
            return Outcome.FAILURE;
        }
        context.report().accept("Raised a banner at " + pos.toShortString() + ".");
        return Outcome.SUCCESS;
    }

    private static boolean matches(BannerDesign design, ItemStack banner) {
        var layers = BannerItems.layers(banner);
        return layers != null && design.finishedBy(BannerItems.base(banner), layers);
    }
}
