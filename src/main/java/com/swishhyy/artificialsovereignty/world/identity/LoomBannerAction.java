package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.identity.BannerDesign;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BannerPatternTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import java.util.List;
import java.util.Map;

/**
 * loom_banner: at a real loom, adds one pattern layer to a carried banner exactly as a player's loom does: one
 * dye of the layer color is used up, and patterns outside vanilla's no-item list need their pattern item carried
 * (kept, as in vanilla). Without pattern/color it adds the next layer of the kingdom's identity banner.
 */
public final class LoomBannerAction implements WorldAction {
    static final int DEFAULT_RADIUS = 6;
    static final int MAX_RADIUS = 8;

    private record Work(ItemStack banner, BannerDesign.Layer layer) {}

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ServerLevel level = context.level();
        Work work = work(context, args);
        if (work == null) return Outcome.FAILURE;
        BlockPos loom = locate(context, args);
        if (loom == null) return Outcome.FAILURE;
        DyeColor color = DyeColor.byName(work.layer().color(), DyeColor.WHITE);
        ItemStack dye = carriedDye(context, color);
        if (dye.isEmpty()) return fail(context, "loom_banner needs a carried " + color.getSerializedName() + "_dye.");
        Holder<BannerPattern> pattern = BannerItems.pattern(level, work.layer().pattern());
        if (!pattern.is(BannerPatternTags.NO_ITEM_REQUIRED) && !carriesPatternItem(context, pattern))
            return fail(context, "loom_banner: the " + work.layer().pattern() + " pattern needs its banner pattern item carried.");
        Outcome reach = GatheringSupport.approach(context, loom, GatheringSupport.REACH);
        if (reach != Outcome.SUCCESS) return reach;
        ItemStack result = work.banner().copyWithCount(1);
        result.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers.Builder()
            .addAll(work.banner().getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY)).add(pattern, color).build());
        work.banner().shrink(1);
        dye.shrink(1);
        GatheringSupport.giveOrDrop(context, List.of(result));
        level.playSound(null, loom, SoundEvents.UI_LOOM_TAKE_RESULT, SoundSource.BLOCKS, 1.0f, 1.0f);
        context.report().accept("Wove " + work.layer() + " onto a " + BannerItems.base(result) + " banner at the loom "
            + loom.toShortString() + ".");
        return Outcome.SUCCESS;
    }

    /** The banner to weave and the layer to add: explicit pattern and color, else the kingdom design's next layer. */
    private static Work work(ActionContext context, Map<String, String> args) {
        if (args.containsKey("pattern") || args.containsKey("color")) {
            BannerDesign.Layer layer = new BannerDesign.Layer(args.getOrDefault("pattern", ""), args.getOrDefault("color", ""));
            ItemStack banner = BannerItems.carried(context, stack -> layers(stack) < BannerDesign.MAX_LAYERS);
            if (banner.isEmpty()) return failed(context, "loom_banner needs a carried banner with fewer than " + BannerDesign.MAX_LAYERS + " layers.");
            return new Work(banner, layer);
        }
        var identity = context.kingdom().identity;
        BannerDesign design = identity == null ? null : identity.banner;
        if (design == null) throw new IllegalArgumentException("loom_banner needs pattern and color, or a banner in your identity");
        if (design.layers().isEmpty()) return failed(context, "loom_banner: your banner design is a plain " + design.base() + " banner; craft it instead.");
        ItemStack best = ItemStack.EMPTY;
        int bestLayers = -1;
        var inventory = context.actor().getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!BannerItems.isBanner(stack)) continue;
            var existing = BannerItems.layers(stack);
            if (existing != null && design.startedBy(BannerItems.base(stack), existing) && design.next(existing) != null && existing.size() > bestLayers) {
                best = stack;
                bestLayers = existing.size();
            }
        }
        if (best.isEmpty()) return failed(context, "loom_banner needs a carried " + design.base() + "_banner (plain or partly woven to " + design + ").");
        return new Work(best, design.next(BannerItems.layers(best)));
    }

    private static int layers(ItemStack banner) {
        return banner.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY).layers().size();
    }

    /** Explicit loom position (within sight) or the nearest loaded loom within the radius. */
    private static BlockPos locate(ActionContext context, Map<String, String> args) {
        ServerLevel level = context.level();
        if (args.containsKey("x") || Boolean.parseBoolean(args.get("remembered"))) {
            BlockPos pos = GatheringSupport.position(context, args);
            if (!BannerItems.withinSight(context, pos, "loom_banner")) return null;
            if (GatheringSupport.loaded(level, pos) && level.getBlockState(pos).is(Blocks.LOOM)) return pos;
            return failed(context, "loom_banner: no loom at " + pos.toShortString() + ".");
        }
        int radius = GatheringSupport.number(args, "radius", DEFAULT_RADIUS, 1, MAX_RADIUS);
        BlockPos origin = context.actor().blockPosition();
        BlockPos best = null;
        for (BlockPos probe : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius)))
            if (GatheringSupport.loaded(level, probe) && level.getBlockState(probe).is(Blocks.LOOM)
                && (best == null || probe.distSqr(origin) < best.distSqr(origin))) best = probe.immutable();
        return best != null ? best : failed(context, "loom_banner: no loom within " + radius + " blocks.");
    }

    private static ItemStack carriedDye(ActionContext context, DyeColor color) {
        var inventory = context.actor().getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(ItemTags.LOOM_DYES) && stack.get(DataComponents.DYE) == color) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean carriesPatternItem(ActionContext context, Holder<BannerPattern> pattern) {
        var inventory = context.actor().getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            var provides = stack.is(ItemTags.LOOM_PATTERNS) ? stack.get(DataComponents.PROVIDES_BANNER_PATTERNS) : null;
            if (provides != null && provides.contains(pattern)) return true;
        }
        return false;
    }

    private static Outcome fail(ActionContext context, String reason) {
        context.report().accept(reason);
        return Outcome.FAILURE;
    }

    private static <T> T failed(ActionContext context, String reason) {
        context.report().accept(reason);
        return null;
    }
}
