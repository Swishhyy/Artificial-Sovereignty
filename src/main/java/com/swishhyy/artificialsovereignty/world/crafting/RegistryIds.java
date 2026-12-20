package com.swishhyy.artificialsovereignty.world.crafting;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Resolves King-supplied IDs against the live registries; unknown IDs are argument errors. */
public final class RegistryIds {
    private RegistryIds() {}

    public static Identifier id(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing identifier");
        Identifier id = Identifier.tryParse(value.contains(":") ? value : "minecraft:" + value);
        if (id == null) throw new IllegalArgumentException("malformed item or block ID '" + value + "'; IDs are lowercase, e.g. oak_log or minecraft:stone");
        return id;
    }

    public static Item item(String value) {
        Item item = BuiltInRegistries.ITEM.getValue(id(value));
        if (item == null || item == Items.AIR) throw new IllegalArgumentException("Unknown item " + value);
        return item;
    }

    public static Block block(String value) {
        Block block = BuiltInRegistries.BLOCK.getValue(id(value));
        if (block == null || block == Blocks.AIR) throw new IllegalArgumentException("Unknown block " + value);
        return block;
    }

    public static String of(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }
}
