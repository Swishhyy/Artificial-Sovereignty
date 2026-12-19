package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Standing offers are fulfilled only in person, with both inventories available. */
record Barter(String give, int quantity, String receive, int price) {
    private static Item resolve(String name) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(name));
        if (item == null || item == Items.AIR) throw new IllegalArgumentException("Unknown trade item");
        return item;
    }

    void validate() {
        if (quantity < 1 || quantity > 64 || price < 1 || price > 64 || resolve(give) == resolve(receive))
            throw new IllegalArgumentException("Invalid barter quantities or items");
    }

    boolean exchange(Container seller, Container buyer) {
        validate();
        Item goods = resolve(give), payment = resolve(receive);
        if (seller == buyer || PhysicalInventory.count(seller, goods) < quantity
            || PhysicalInventory.count(buyer, payment) < price
            || PhysicalInventory.capacity(buyer, goods) < quantity
            || PhysicalInventory.capacity(seller, payment) < price) return false;
        if (!PhysicalInventory.transfer(buyer, seller, payment, price)) return false;
        if (PhysicalInventory.transfer(seller, buyer, goods, quantity)) return true;
        PhysicalInventory.transfer(seller, buyer, payment, price);
        return false;
    }
}
