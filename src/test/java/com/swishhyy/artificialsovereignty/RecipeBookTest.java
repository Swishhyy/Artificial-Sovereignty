package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.knowledge.RecipeBook;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.crafting.RecipeMemory;
import com.swishhyy.artificialsovereignty.world.memory.MemorySnapshots;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class RecipeBookTest {
    @Test void aGridThatWorkedIsRememberedAndReusableByName() {
        var book = new RecipeBook();
        String grid = "white_wool,white_wool,white_wool,oak_planks,oak_planks,oak_planks,-,-,-";
        assertNotNull(RecipeMemory.learn(book, "craft", Map.of("item", "minecraft:white_bed", "grid", grid, "size", "3")));
        assertArrayEquals(new String[] {grid, "3"}, book.grid("white_bed"));
        assertNull(RecipeMemory.learn(book, "craft", Map.of("item", "white_bed", "grid", grid, "size", "3")), "nothing new the second time");
        book.lookedUp("white_bed", "some lookup text");
        assertArrayEquals(new String[] {grid, "3"}, book.grid("white_bed"), "a lookup never replaces a recipe that worked");
        assertTrue(book.render(500).contains("made before: white_bed"));
    }

    @Test void lookupsAreKeptUntilTheItemIsMade() {
        var book = new RecipeBook();
        book.lookedUp("furnace", "furnace: 8 cobblestone at a crafting_table");
        assertTrue(book.render(500).contains("looked up, not made yet: furnace"));
        assertNotNull(RecipeMemory.learn(book, "craft", Map.of("item", "furnace")));
        assertTrue(book.entries().get("furnace").startsWith("craft item=furnace"));
        assertNull(RecipeMemory.learn(book, "move_to", Map.of("item", "furnace")), "only crafting steps teach recipes");
    }

    @Test void snapshotsDescribeWhatTheKingdomKnows() {
        var kingdom = new KingdomState();
        kingdom.recipeBook().learn("torch", "craft item=torch: 4 from {coal=1, stick=1} (no table needed)");
        kingdom.government.relationships.put("player:Dylan", "hostile");
        var files = MemorySnapshots.build(kingdom);
        assertEquals(java.util.Set.of("places.md", "relations.md", "crafting.md"), files.keySet());
        assertTrue(files.get("crafting.md").contains("- torch: craft item=torch"));
        assertTrue(files.get("relations.md").contains("- player:Dylan: hostile"));
        assertTrue(files.get("places.md").startsWith("# Places"));
    }
}
