package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeCatalog;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeQuery;
import org.junit.jupiter.api.Test;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

class CraftingKnowledgeTest {
    @Test
    void prefixedQueriesParseAndOthersFallThrough() {
        assertEquals(Optional.of(new KnowledgeQuery(KnowledgeQuery.Kind.RECIPE, "bread")), KnowledgeQuery.parse("recipe:bread"));
        assertEquals(Optional.of(new KnowledgeQuery(KnowledgeQuery.Kind.TOOL, "minecraft:stone")), KnowledgeQuery.parse(" Tool:minecraft:stone "));
        assertEquals(KnowledgeQuery.Kind.USES, KnowledgeQuery.parse("uses:iron_ingot").orElseThrow().kind());
        assertEquals(KnowledgeQuery.Kind.WORKSTATION, KnowledgeQuery.parse("workstation:mymod:gear").orElseThrow().kind());
        assertTrue(KnowledgeQuery.parse("iron furnace").isEmpty());
        assertTrue(KnowledgeQuery.parse("template:farm").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> KnowledgeQuery.parse("recipe:"));
        assertThrows(IllegalArgumentException.class, () -> KnowledgeQuery.parse("recipe:iron ingot"));
        assertThrows(IllegalArgumentException.class, () -> KnowledgeQuery.parse("uses:a:b:c"));
    }

    @Test
    void alternativesAreShortAndBounded() {
        assertEquals("-", KnowledgeQuery.alternatives(List.of()));
        assertEquals("stick|mymod:rod", KnowledgeQuery.alternatives(List.of("minecraft:stick", "mymod:rod")));
        assertEquals("a|b|c|+2 more", KnowledgeQuery.alternatives(List.of("a", "b", "c", "d", "e")));
    }

    @Test
    void answersNeverExceedTheirBudget() {
        assertEquals("recipe:dirt: none", KnowledgeQuery.answer("recipe:dirt", List.of(), "none"));
        assertEquals("q: a; b", KnowledgeQuery.answer("q", List.of("a", "b"), "none"));
        List<String> many = Collections.nCopies(200, "furnace 10.0s: raw_iron -> 1 iron_ingot");
        String answer = KnowledgeQuery.answer("uses:raw_iron", many, "none");
        assertTrue(answer.length() <= KnowledgeQuery.MAX_ANSWER_CHARS, answer.length() + "");
        assertTrue(answer.endsWith(" more)"), answer);
        // A last line that fits exactly needs no room reserved for an omission note.
        String line = "x".repeat(KnowledgeQuery.MAX_ANSWER_CHARS - "q: ".length());
        assertEquals("q: " + line, KnowledgeQuery.answer("q", List.of(line), "none"));
    }

    @Test
    void catalogCoversStationPrimitivesAndStarterFacts() {
        for (String primitive : List.of("stonecut", "smith", "equip_armor", "unequip_armor"))
            assertTrue(PrimitiveCatalog.contains(primitive), primitive);
        assertTrue(PrimitiveCatalog.reference().contains("smoker"));
        assertTrue(KnowledgeCatalog.search("fuel").stream().anyMatch(fact -> fact.contains("lava bucket 100")));
        assertTrue(KnowledgeCatalog.search("tiers").stream().anyMatch(fact -> fact.contains("netherite")));
        assertTrue(KnowledgeCatalog.search("hunger").stream().anyMatch(fact -> fact.contains("bread 5")));
    }
}
