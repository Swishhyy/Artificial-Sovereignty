package com.swishhyy.artificialsovereignty;

import com.google.gson.Gson;
import com.swishhyy.artificialsovereignty.knowledge.EquipmentCensus;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeCatalog;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeLedger;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeQuery;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeRetrieval;
import com.swishhyy.artificialsovereignty.knowledge.RecipePlanner;
import com.swishhyy.artificialsovereignty.memory.MemoryEvent;
import com.swishhyy.artificialsovereignty.world.crafting.ExperienceLevels;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class CraftingKnowledgeWave3Test {
    private static final String LOG = "minecraft:oak_log";
    private static final String PLANKS = "minecraft:oak_planks";
    private static final String STICK = "minecraft:stick";
    private static final String COBBLE = "minecraft:cobblestone";
    private static final String PICKAXE = "minecraft:stone_pickaxe";
    private static final String INGOT = "minecraft:iron_ingot";
    private static final String BLOCK = "minecraft:iron_block";

    private static final Map<String, List<RecipePlanner.Option>> BOOK = Map.of(
        PLANKS, List.of(new RecipePlanner.Option("crafting", 4, List.of(List.of(LOG)))),
        STICK, List.of(new RecipePlanner.Option("crafting", 4, List.of(List.of(PLANKS), List.of(PLANKS)))),
        PICKAXE, List.of(new RecipePlanner.Option("crafting table", 1,
            List.of(List.of(COBBLE), List.of(COBBLE), List.of(COBBLE), List.of(STICK), List.of(STICK)))),
        INGOT, List.of(new RecipePlanner.Option("crafting", 9, List.of(List.of(BLOCK)))),
        BLOCK, List.of(new RecipePlanner.Option("crafting table", 1, List.of(
            List.of(INGOT), List.of(INGOT), List.of(INGOT), List.of(INGOT), List.of(INGOT),
            List.of(INGOT), List.of(INGOT), List.of(INGOT), List.of(INGOT)))));

    private static RecipePlanner.Plan plan(String item, Map<String, Integer> stock) {
        return RecipePlanner.plan(item, 1, output -> BOOK.getOrDefault(output, List.of()), stock);
    }

    @Test
    void plannerExpandsToRawMaterialsInDependencyOrder() {
        RecipePlanner.Plan plan = plan(PICKAXE, Map.of());
        assertEquals(Map.of(COBBLE, 3, LOG, 1), plan.raw());
        assertEquals(3, plan.steps().size());
        assertTrue(plan.steps().get(0).contains("oak_planks"));
        assertTrue(plan.steps().get(1).contains("stick"));
        assertTrue(plan.steps().get(2).contains("stone_pickaxe"));
        assertFalse(plan.readyNow());
    }

    @Test
    void plannerConsumesStockBeforeCrafting() {
        RecipePlanner.Plan plan = plan(PICKAXE, Map.of(COBBLE, 5, STICK, 2));
        assertTrue(plan.readyNow());
        assertEquals(Map.of(COBBLE, 3, STICK, 2), plan.used());
        assertEquals(1, plan.steps().size());
        assertTrue(RecipePlanner.lines(plan, true).getFirst().startsWith("craftable now"));
    }

    @Test
    void plannerTreatsPackingCyclesAsRaw() {
        RecipePlanner.Plan plan = plan(INGOT, Map.of());
        assertEquals(Map.of(BLOCK, 1), plan.raw(), "the only recipe unpacks a block; the block itself needs ingots");
        assertThrows(IllegalArgumentException.class, () -> RecipePlanner.plan(INGOT, 0, item -> List.of(), Map.of()));
    }

    @Test
    void plannerFindsTheVariantAndRecipeThatStockCanSatisfy() {
        String birchLog = "minecraft:birch_log";
        String birchPlanks = "minecraft:birch_planks";
        String bamboo = "minecraft:bamboo";
        List<String> anyPlanks = List.of(PLANKS, birchPlanks);
        Map<String, List<RecipePlanner.Option>> book = Map.of(
            PLANKS, List.of(new RecipePlanner.Option("crafting", 4, List.of(List.of(LOG)))),
            birchPlanks, List.of(new RecipePlanner.Option("crafting", 4, List.of(List.of(birchLog)))),
            STICK, List.of(
                new RecipePlanner.Option("crafting", 1, List.of(List.of(bamboo), List.of(bamboo))),
                new RecipePlanner.Option("crafting", 4, List.of(anyPlanks, anyPlanks))));
        RecipePlanner.Book lookup = output -> book.getOrDefault(output, List.of());

        RecipePlanner.Plan fromBirch = RecipePlanner.plan(STICK, 4, lookup, Map.of(birchLog, 1));
        assertTrue(fromBirch.readyNow(), fromBirch.toString());
        assertEquals(Map.of(birchLog, 1), fromBirch.used());

        RecipePlanner.Plan withoutStock = RecipePlanner.plan(STICK, 1, lookup, Map.of());
        assertEquals(Map.of(bamboo, 2), withoutStock.raw(), "without stock the first listed recipe is shown");
    }

    @Test
    void newQueryKindsParse() {
        assertEquals(KnowledgeQuery.Kind.CRAFTABLE, KnowledgeQuery.parse("craftable:stone_pickaxe").orElseThrow().kind());
        assertEquals(KnowledgeQuery.Kind.ENCHANTMENT, KnowledgeQuery.parse("enchantment:minecraft:sharpness").orElseThrow().kind());
        assertEquals("zombie", KnowledgeQuery.parse("MOB: zombie").orElseThrow().subject());
        assertEquals("recipe:bread", KnowledgeQuery.parse("Recipe: minecraft:bread").orElseThrow().term());
        assertThrows(IllegalArgumentException.class, () -> KnowledgeQuery.parse("block:${target}"));
        assertTrue(KnowledgeQuery.parse("how do portals work").isEmpty());
    }

    @Test
    void ledgerKeepsMostRecentFactsAndSurvivesSerialization() {
        KnowledgeLedger ledger = new KnowledgeLedger();
        for (int i = 0; i < KnowledgeLedger.MAX_FACTS + 5; i++) ledger.remember("item:" + i, "item:" + i + ": answer", i);
        assertEquals(KnowledgeLedger.MAX_FACTS, ledger.facts().size());
        assertFalse(ledger.knows("item:0"));
        ledger.remember("item:10", "item:10: refreshed", 99);
        assertEquals("item:10", ledger.facts().getLast().term());
        assertTrue(ledger.render(10_000, fact -> false).startsWith("(day 99) item:10: refreshed"));
        assertFalse(ledger.render(10_000, fact -> fact.term().equals("item:10")).contains("refreshed"));
        assertTrue(ledger.render(30, fact -> false).length() <= 30);
        ledger.remember("x", "y".repeat(1000), 1);
        assertEquals(KnowledgeLedger.MAX_FACT, ledger.facts().getLast().answer().length());

        Gson gson = new Gson();
        KnowledgeLedger copy = gson.fromJson(gson.toJson(ledger), KnowledgeLedger.class);
        assertTrue(copy.knows("item:10"));
        assertEquals(0, gson.fromJson("{}", KnowledgeLedger.class).facts().size(), "old saves load an empty ledger");
    }

    @Test
    void retrievalPrefersFailuresThenNeedsThenNewDiscoveries() {
        List<MemoryEvent> events = List.of(
            new MemoryEvent(3, "action_failure", "a-b failed craft {item=stone_pickaxe, count=1}"),
            new MemoryEvent(3, "action_failure", "a-b failed mine_block {block=iron_ore, x=1}"),
            new MemoryEvent(4, "shortage", "a-b could not pay upkeep."),
            new MemoryEvent(4, "action_failure", "a-b failed craft {item=${wanted}}"));
        var terms = KnowledgeRetrieval.terms(events, Map.of("minecraft:glass", 4, "minecraft:stone", 0),
            List.of(new KnowledgeRetrieval.Discovery("diamond_ore", true, 4), new KnowledgeRetrieval.Discovery("coal_ore", true, 1)),
            5, term -> term.equals("tool:iron_ore"));
        assertEquals(List.of("recipe:bread", "recipe:stone_pickaxe", "recipe:glass", "tool:diamond_ore"), terms);
    }

    @Test
    void retrievalIsBounded() {
        var discoveries = List.of(new KnowledgeRetrieval.Discovery("lava", false, 9));
        var many = Map.of("a", 1, "b", 1, "c", 1, "d", 1, "e", 1);
        assertEquals(KnowledgeRetrieval.MAX_TERMS, KnowledgeRetrieval.terms(List.of(), many, discoveries, 9, term -> false).size());
        assertEquals(List.of("block:lava"), KnowledgeRetrieval.terms(List.of(), Map.of(), discoveries, 9, term -> false));
        var brew = List.of(new MemoryEvent(9, "action_failure", "a failed brew {operation=ingredient, item=nether_wart}"));
        assertEquals(List.of("brewing:nether_wart"), KnowledgeRetrieval.terms(brew, Map.of(), List.of(), 9, term -> false));
    }

    @Test
    void equipmentCensusCountsOnlyGear() {
        assertTrue(EquipmentCensus.isEquipment("minecraft:iron_pickaxe"));
        assertTrue(EquipmentCensus.isEquipment("minecraft:stone_axe"));
        assertTrue(EquipmentCensus.isEquipment("minecraft:crossbow"));
        assertTrue(EquipmentCensus.isEquipment("minecraft:shield"));
        assertFalse(EquipmentCensus.isEquipment("minecraft:bowl"));
        assertFalse(EquipmentCensus.isEquipment("minecraft:oak_log"));
        EquipmentCensus census = new EquipmentCensus();
        assertEquals("", census.render());
        census.carried("minecraft:iron_sword", 1);
        census.carried("minecraft:bread", 5);
        census.stored("minecraft:iron_helmet", 2);
        census.unloadedCitizen();
        String text = census.render();
        assertTrue(text.contains("iron_sword=1") && text.contains("iron_helmet=2") && text.contains("1 citizens not loaded"));
        assertFalse(text.contains("bread"));
    }

    @Test
    void catalogCoversNewTopics() {
        for (String topic : List.of("weather", "night", "rail", "redstone", "portal", "enchanting", "brewing", "breed", "hostile"))
            assertFalse(KnowledgeCatalog.search(topic).isEmpty(), topic);
        assertTrue(KnowledgeCatalog.search("portal").stream().noneMatch(fact -> fact.contains("does not yet provide")));
    }

    @Test
    void experienceLevelsFollowVanillaArithmetic() {
        assertEquals(7, ExperienceLevels.totalFor(1));
        assertEquals(1395, ExperienceLevels.totalFor(30));
        assertEquals(30, ExperienceLevels.levelOf(1395));
        assertEquals(29, ExperienceLevels.levelOf(1394));
        assertEquals(ExperienceLevels.totalFor(27), ExperienceLevels.spendLevels(ExperienceLevels.totalFor(30), 3));
        assertThrows(IllegalArgumentException.class, () -> ExperienceLevels.spendLevels(10, 5));
        assertEquals(0, ExperienceLevels.accepted(ExperienceLevels.maxPoints(), 50));
        assertEquals(50, ExperienceLevels.accepted(0, 50));
    }
}
