package com.swishhyy.artificialsovereignty.economy;

import net.minecraft.world.Container;
import net.minecraft.world.item.Item;

/** A Minecraft container as an {@link ItemExchange.Stock}, counting only plain (component-free) stacks. */
public record ContainerStock(Container container) implements ItemExchange.Stock<Item> {
    @Override public int count(Item item) {
        return PhysicalInventory.count(container, item);
    }

    @Override public int capacity(Item item) {
        return PhysicalInventory.capacity(container, item);
    }

    @Override public void take(Item item, int count) {
        if (!PhysicalInventory.take(container, item, count)) throw new IllegalStateException("Container changed during an item exchange");
    }

    @Override public void put(Item item, int count) {
        if (!PhysicalInventory.put(container, item, count)) throw new IllegalStateException("Container changed during an item exchange");
    }
}
