package com.swishhyy.artificialsovereignty.world;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class BarterPurchaseTest {
    @Test void playerPurchaseRoutesGoodsToThePlayerAndPriceToTheKing() {
        // InventoryExchange.execute runs this exchange and refuses goods landing outside the 36 main slots.
        var exchange = new Barter("bread", 2, "minecraft:wheat", 3).playerPurchase();
        assertEquals(Map.of("minecraft:wheat", 3), exchange.fromPlayer());
        assertEquals(Map.of("minecraft:bread", 2), exchange.fromKing());
    }
}
