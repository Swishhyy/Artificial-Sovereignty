package com.swishhyy.artificialsovereignty.mixin;

import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Smelting experience a furnace has banked; vanilla only clears it when a player is awarded it. */
@Mixin(AbstractFurnaceBlockEntity.class)
public interface FurnaceRecipesUsedAccessor {
    @Accessor("recipesUsed")
    Reference2IntOpenHashMap<ResourceKey<Recipe<?>>> sovereignty$recipesUsed();
}
