package com.swishhyy.artificialsovereignty.world.identity;

import com.swishhyy.artificialsovereignty.identity.BannerDesign;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

/** Real banner items in a kingdom's design, for the banners a King spawns with. */
public final class KingdomBanners {
    private KingdomBanners() {}

    /** Puts up to count banners of the design into free slots; returns how many fit. */
    public static int give(ServerLevel level, Container inventory, BannerDesign design, int count) {
        ItemStack template = stack(level, design);
        int given = 0;
        for (int slot = 0; slot < inventory.getContainerSize() && given < count; slot++) {
            if (!inventory.getItem(slot).isEmpty()) continue;
            int amount = Math.min(count - given, template.getMaxStackSize());
            inventory.setItem(slot, template.copyWithCount(amount));
            given += amount;
        }
        return given;
    }

    static ItemStack stack(ServerLevel level, BannerDesign design) {
        ItemStack banner = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(design.base() + "_banner")));
        var layers = new BannerPatternLayers.Builder();
        for (BannerDesign.Layer layer : design.layers())
            layers.add(BannerItems.pattern(level, layer.pattern()), DyeColor.byName(layer.color(), DyeColor.WHITE));
        banner.set(DataComponents.BANNER_PATTERNS, layers.build());
        return banner;
    }
}
