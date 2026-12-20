package com.swishhyy.artificialsovereignty.world.knowledge;

import com.swishhyy.artificialsovereignty.knowledge.EquipmentCensus;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeQuery;
import com.swishhyy.artificialsovereignty.knowledge.KnowledgeRetrieval;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.crafting.RegistryIds;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** The "known facts", "relevant knowledge" and "equipment" observation sections. */
public final class KnowledgeObservation {
    public static final int MAX_KNOWN_FACTS = 2000;
    public static final int MAX_RELEVANT = 1600;
    public static final int MAX_EQUIPMENT = 800;

    private KnowledgeObservation() {}

    public static String knownFacts(ObservationContext context) {
        var ledger = context.kingdom().knowledgeLedger;
        String notes = context.kingdom().knowledgeNotes;
        // The latest answers are already in the knowledge reference; list only older ones here.
        return ledger == null ? "" : ledger.render(MAX_KNOWN_FACTS, fact -> notes != null && notes.contains(fact.answer()));
    }

    /** Answers chosen from recent failures, shortages, unmet material needs and new discoveries. */
    public static String relevant(ObservationContext context) {
        KingdomState kingdom = context.kingdom();
        Map<String, Integer> stock = KingdomStock.of(kingdom, context.king());
        List<String> terms = KnowledgeRetrieval.terms(kingdom.eventMemory().events(), missing(kingdom, stock),
            discoveries(kingdom), context.day(), kingdom.knowledgeLedger()::knows);
        StringBuilder text = new StringBuilder();
        for (String term : terms) {
            String answer;
            try {
                answer = KnowledgeAnswers.live(context.server(), kingdom, context.king(), KnowledgeQuery.parse(term).orElseThrow(), term);
            } catch (IllegalArgumentException unknown) {
                // A failed action can name an ID that no longer exists; there is nothing to explain.
                continue;
            }
            text.append(answer).append('\n');
        }
        return text.toString().strip();
    }

    /** Items open tasks and unfinished projects still need beyond known stock, keyed by full ID. */
    private static Map<String, Integer> missing(KingdomState kingdom, Map<String, Integer> stock) {
        Map<String, Integer> needed = new TreeMap<>();
        if (kingdom.construction != null) kingdom.construction.projects.values().forEach(project -> {
            if (!project.complete) project.missing.forEach((item, count) -> needed.merge(full(item), count, Integer::sum));
        });
        if (kingdom.management != null) kingdom.management.tasks.values().forEach(task -> {
            if (!task.status.closed()) task.requires.forEach((item, count) -> needed.merge(full(item), count, Integer::sum));
        });
        needed.replaceAll((item, count) -> count - stock.getOrDefault(item, 0));
        return needed;
    }

    private static String full(String item) {
        return item.contains(":") ? item : "minecraft:" + item;
    }

    private static List<KnowledgeRetrieval.Discovery> discoveries(KingdomState kingdom) {
        List<KnowledgeRetrieval.Discovery> found = new ArrayList<>();
        for (var feature : GeographyMemory.of(kingdom).features())
            if (feature.kind == FeatureKind.ORE || feature.kind == FeatureKind.DANGER)
                found.add(new KnowledgeRetrieval.Discovery(feature.detail, feature.kind == FeatureKind.ORE, feature.firstSeenDay));
        return found;
    }

    /** Tools, weapons and armor carried or worn by loaded citizens (and the King) and in counted storage. */
    public static String equipment(ObservationContext context) {
        EquipmentCensus census = new EquipmentCensus();
        if (context.king() != null && context.king().isAlive()) count(context.king(), census);
        for (CitizenState worker : context.kingdom().workers) {
            Villager villager = loaded(context.server(), worker.uuid);
            if (villager == null || !villager.isAlive()) census.unloadedCitizen();
            else count(villager, census);
        }
        var construction = context.kingdom().construction;
        if (construction != null) construction.storage().sites.values().forEach(site -> {
            if (!site.destroyed) site.counts.forEach((item, count) -> census.stored(full(item), count));
        });
        return census.render();
    }

    private static void count(Villager villager, EquipmentCensus census) {
        var inventory = villager.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!stack.isEmpty()) census.carried(RegistryIds.of(stack.getItem()), stack.getCount());
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            var stack = villager.getItemBySlot(slot);
            if (!stack.isEmpty()) census.carried(RegistryIds.of(stack.getItem()), stack.getCount());
        }
    }

    private static Villager loaded(MinecraftServer server, String rawUuid) {
        UUID uuid;
        try {
            uuid = UUID.fromString(rawUuid);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels())
            if (level.getEntity(uuid) instanceof Villager villager) return villager;
        return null;
    }
}
