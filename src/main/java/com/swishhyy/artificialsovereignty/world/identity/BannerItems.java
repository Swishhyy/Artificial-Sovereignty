package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.identity.BannerDesign;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Reads real banner items as kingdom banner designs, and finds carried banners, shared by the banner primitives. */
final class BannerItems {
    /** Explicit coordinates farther than this are refused before they are read, so they cannot probe distant blocks. */
    static final double SIGHT = 16;

    private BannerItems() {}

    static boolean isBanner(ItemStack stack) {
        return stack.getItem() instanceof BannerItem;
    }

    static String base(ItemStack banner) {
        return ((BannerItem) banner.getItem()).getColor().getSerializedName();
    }

    /** The banner's layers as design layers, or null when one of them is not a vanilla loom pattern. */
    static List<BannerDesign.Layer> layers(ItemStack banner) {
        List<BannerDesign.Layer> layers = new ArrayList<>();
        for (BannerPatternLayers.Layer layer : banner.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY).layers()) {
            var key = layer.pattern().unwrapKey().orElse(null);
            if (key == null || !key.identifier().getNamespace().equals("minecraft") || !BannerDesign.PATTERNS.contains(key.identifier().getPath()))
                return null;
            layers.add(new BannerDesign.Layer(key.identifier().getPath(), layer.color().getSerializedName()));
        }
        return layers;
    }

    /** First carried banner stack matching the test, or EMPTY; the stack itself, so spending it uses the real item. */
    static ItemStack carried(ActionContext context, Predicate<ItemStack> test) {
        var inventory = context.actor().getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (isBanner(stack) && test.test(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    static Holder<BannerPattern> pattern(ServerLevel level, String name) {
        var key = ResourceKey.create(Registries.BANNER_PATTERN, Identifier.withDefaultNamespace(name));
        return level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN).get(key)
            .orElseThrow(() -> new IllegalArgumentException("Banner pattern " + name + " is not available on this server"));
    }

    static boolean withinSight(ActionContext context, BlockPos pos, String action) {
        if (GatheringSupport.near(context, pos, SIGHT)) return true;
        context.report().accept(action + ": " + pos.toShortString() + " is more than " + (int) SIGHT + " blocks away.");
        return false;
    }
}
