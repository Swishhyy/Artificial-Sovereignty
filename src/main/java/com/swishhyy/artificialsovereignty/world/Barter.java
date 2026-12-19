package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import com.swishhyy.artificialsovereignty.players.Exchange;
import com.swishhyy.artificialsovereignty.world.players.InventoryExchange;
import java.util.Map;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Standing offers are fulfilled only in person, with both inventories available. */
record Barter(String give, int quantity, String receive, int price) {
    private static Item resolve(String name) {
        if (name == null || !name.matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+"))
            throw new IllegalArgumentException("offer give and receive must be item IDs, got '" + name + "'; e.g. {\"give\":\"bread\",\"quantity\":1,\"receive\":\"wheat\",\"price\":3}");
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(name));
        if (item == null || item == Items.AIR) throw new IllegalArgumentException("offer item '" + name + "' does not exist; e.g. {\"give\":\"bread\",\"quantity\":1,\"receive\":\"wheat\",\"price\":3}");
        return item;
    }

    /** This offer as a player-to-King exchange: the player pays the price and receives the goods. */
    Exchange playerPurchase() {
        return new Exchange(Map.of(Exchange.canonicalItem(receive), price), Map.of(Exchange.canonicalItem(give), quantity));
    }

    void validate() {
        if (quantity < 1 || quantity > 64 || price < 1 || price > 64 || resolve(give) == resolve(receive))
            throw new IllegalArgumentException("offer needs quantity and price 1-64 and different give and receive items, got " + this + "; e.g. {\"give\":\"bread\",\"quantity\":1,\"receive\":\"wheat\",\"price\":3}");
    }

    boolean exchange(Container seller, Container buyer) {
        validate();
        // A player's purchase may land only in the 36 main slots, never armor, off-hand, body or saddle.
        if (buyer instanceof Inventory player) return InventoryExchange.execute(player, seller, playerPurchase());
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
