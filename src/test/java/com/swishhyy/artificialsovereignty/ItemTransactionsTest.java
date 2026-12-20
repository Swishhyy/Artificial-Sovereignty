package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.economy.ItemExchange;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.crafting.RegistryIds;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The Minecraft-free halves of item transactions and action argument parsing. PhysicalInventory, FurnaceWork's
 * slot stock and InventoryExchange need bound item components (a running server), so they are covered in game.
 */
class ItemTransactionsTest {
    /** A stock with fixed per-item capacity, like a container with a few free slots. */
    private static final class Stock implements ItemExchange.Stock<String> {
        final Map<String, Integer> held = new HashMap<>();
        final int room;

        Stock(int room, Map<String, Integer> held) {
            this.room = room;
            this.held.putAll(held);
        }

        @Override public int count(String item) { return held.getOrDefault(item, 0); }
        @Override public int capacity(String item) { return room; }
        @Override public void take(String item, int count) { held.merge(item, -count, Integer::sum); }
        @Override public void put(String item, int count) { held.merge(item, count, Integer::sum); }
    }

    @Test void exchangeConsumesInputsAndStoresOutputTogether() {
        Stock inventory = new Stock(64, Map.of("log", 2));
        assertTrue(ItemExchange.exchange(inventory, Map.of("log", 1), "planks", 4));
        assertEquals(Map.of("log", 1, "planks", 4), inventory.held);
    }

    @Test void exchangeChangesNothingWithoutInputsOrRoom() {
        Stock missing = new Stock(64, Map.of("log", 1));
        assertFalse(ItemExchange.exchange(missing, Map.of("log", 2), "planks", 8));
        assertEquals(Map.of("log", 1), missing.held);
        // Room is checked before inputs are consumed, even though consuming would free a slot.
        Stock full = new Stock(0, Map.of("log", 1));
        assertFalse(ItemExchange.exchange(full, Map.of("log", 1), "planks", 4));
        assertEquals(Map.of("log", 1), full.held);
        assertFalse(ItemExchange.exchange(missing, Map.of(), "planks", 4));
        assertFalse(ItemExchange.exchange(missing, Map.of("log", 1), "planks", 0));
    }

    @Test void moveIsAllOrNothingBetweenDifferentStocks() {
        Stock from = new Stock(64, Map.of("bread", 3)), to = new Stock(2, Map.of());
        assertFalse(ItemExchange.move(from, to, "bread", 3), "no room for all three");
        assertEquals(3, from.count("bread"));
        assertEquals(0, to.count("bread"));
        assertTrue(ItemExchange.move(from, to, "bread", 2));
        assertEquals(1, from.count("bread"));
        assertEquals(2, to.count("bread"));
        assertFalse(ItemExchange.move(from, to, "bread", 5), "more than held");
        assertFalse(ItemExchange.move(from, from, "bread", 1), "a stock never trades with itself");
        assertFalse(ItemExchange.move(from, to, "bread", 0));
    }

    @Test void malformedIdsAreArgumentErrorsThatFailOneStep() {
        // Identifier.parse throws IdentifierException, which the interpreter does not treat as a failed step.
        for (String bad : new String[] {"Stone", "oak log", "minecraft:Stone", "a:b:c"}) {
            assertThrows(IllegalArgumentException.class, () -> GatheringSupport.id(bad), bad);
            assertThrows(IllegalArgumentException.class, () -> RegistryIds.id(bad), bad);
        }
        assertThrows(IllegalArgumentException.class, () -> GatheringSupport.id(" "));
        assertEquals("minecraft:stone", GatheringSupport.id("stone").toString());
        assertEquals("mymod:ore", GatheringSupport.id("mymod:ore").toString());
    }

    @Test void buildProgressBelongsToOneBuild() {
        CitizenState citizen = new CitizenState();
        citizen.buildTarget("hut@1");
        citizen.blueprintIndex = 12;
        citizen.buildTarget("hut@1");
        assertEquals(12, citizen.blueprintIndex, "a retry of the same build resumes");
        citizen.buildTarget("wall@2");
        assertEquals(0, citizen.blueprintIndex, "another build starts at its first block");
        citizen.blueprintIndex = 5;
        citizen.assign("builder");
        assertNull(citizen.blueprintKey);
        citizen.buildTarget("wall@2");
        assertEquals(0, citizen.blueprintIndex);
    }
}
