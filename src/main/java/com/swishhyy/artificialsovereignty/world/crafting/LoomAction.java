package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BannerPatternTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Vanilla loom at a nearby loom: adds one dyed pattern layer to a carried banner, consuming the banner's
 * dye. Patterns outside the no-item-required set need a carried banner pattern item that provides them
 * (kept, as in vanilla). A banner holds at most six layers.
 */
public final class LoomAction implements WorldAction {
    private static final int MAX_LAYERS = 6;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        var bannerItem = RegistryIds.item(Arguments.required(arguments, "banner", "carried banner item ID"));
        var dyeItem = RegistryIds.item(Arguments.required(arguments, "dye", "carried dye item ID"));
        var patternId = RegistryIds.id(Arguments.required(arguments, "pattern", "banner pattern ID such as stripe_top"));
        if (!(bannerItem instanceof BannerItem)) throw new IllegalArgumentException(RegistryIds.of(bannerItem) + " is not a banner");
        DyeColor color = new ItemStack(dyeItem).get(DataComponents.DYE);
        if (color == null) throw new IllegalArgumentException(RegistryIds.of(dyeItem) + " is not a dye");
        var patterns = context.server().registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
        Holder<BannerPattern> pattern = patterns.get(ResourceKey.create(Registries.BANNER_PATTERN, patternId))
            .orElseThrow(() -> new IllegalArgumentException("Unknown banner pattern " + patternId));
        Outcome station = Workstations.reach(context, Blocks.LOOM);
        if (station != Outcome.SUCCESS) return station;
        SimpleContainer inventory = context.actor().getInventory();
        if (!pattern.is(BannerPatternTags.NO_ITEM_REQUIRED) && !carriesPatternItem(inventory, pattern)) {
            context.report().accept("loom: pattern " + patternId + " needs a carried banner pattern item that provides it.");
            return Outcome.FAILURE;
        }
        int bannerSlot = CarriedStacks.find(inventory, bannerItem);
        List<CarriedStacks.Take> dye = CarriedStacks.plain(inventory, dyeItem, 1);
        if (bannerSlot < 0 || dye == null) return Outcome.FAILURE;
        ItemStack banner = inventory.getItem(bannerSlot).copyWithCount(1);
        var layers = banner.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY).layers();
        if (layers.size() >= MAX_LAYERS) return Outcome.FAILURE;
        List<BannerPatternLayers.Layer> updated = new ArrayList<>(layers);
        updated.add(new BannerPatternLayers.Layer(pattern, color));
        banner.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers(updated));
        List<CarriedStacks.Take> takes = new ArrayList<>(dye);
        takes.add(new CarriedStacks.Take(bannerSlot, 1));
        return CarriedStacks.exchange(inventory, takes, List.of(banner)) ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    private static boolean carriesPatternItem(SimpleContainer inventory, Holder<BannerPattern> pattern) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var provided = inventory.getItem(slot).get(DataComponents.PROVIDES_BANNER_PATTERNS);
            if (provided != null && provided.contains(pattern)) return true;
        }
        return false;
    }
}
