package com.swishhyy.artificialsovereignty.world.military;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.alchemy.PotionContents;

/** Finding a carried potion of a kind, optionally one whose vanilla contents include a named effect. */
final class Potions {
    private Potions() {}

    /** Inventory slot of the first {@code kind} potion carrying {@code effect} (any when null), or -1. */
    static int find(SimpleContainer inventory, Item kind, String effect) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!stack.is(kind)) continue;
            PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            if (effect == null || has(contents, effect)) return slot;
        }
        return -1;
    }

    private static boolean has(PotionContents contents, String effect) {
        String wanted = effect.contains(":") ? effect : "minecraft:" + effect;
        for (MobEffectInstance instance : contents.getAllEffects())
            if (wanted.equals(BuiltInRegistries.MOB_EFFECT.getKey(instance.getEffect().value()).toString())) return true;
        return false;
    }
}
