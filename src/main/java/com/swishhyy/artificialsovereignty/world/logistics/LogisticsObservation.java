package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.economy.Deal;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.economy.EconomySettings;
import com.swishhyy.artificialsovereignty.logistics.MaterialRequests;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.crafting.RecipeKnowledge;
import com.swishhyy.artificialsovereignty.world.observation.ObservationContext;
import java.util.Map;
import java.util.TreeMap;

/**
 * Observation sections for logistics and the economy. Everything shown is the kingdom's own records
 * (citizen counts, its requests, wages and trades), deals it is party to, and public market facts
 * (other Kings' declared currencies and how often their standing offers were taken).
 */
public final class LogisticsObservation {
    public static final int MAX_LOGISTICS_CHARACTERS = 1800;
    public static final int MAX_PRODUCTION_CHARACTERS = 900;
    public static final int MAX_ECONOMY_CHARACTERS = 1000;
    public static final int MAX_TRADE_CHARACTERS = 1500;
    public static final int MAX_DEAL_CHARACTERS = 1500;
    private static final int MAX_SURPLUS_ITEMS = 8;
    private static final int MAX_RECIPE_ITEMS = 4;
    private static final int MAX_RECIPE_CHARACTERS = 200;

    private LogisticsObservation() {}

    public static String logistics(ObservationContext context) {
        KingdomState kingdom = context.kingdom();
        StorageRegistry storage = kingdom.construction == null ? null : kingdom.construction.storage();
        EconomyRecords economy = kingdom.economy;
        if ((storage == null || storage.sites.isEmpty()) && (economy == null || economy.requests.isEmpty() && economy.routes.isEmpty())) return "";
        StringBuilder text = new StringBuilder();
        Map<String, Integer> indexed = storage == null ? Map.of() : storage.totals();
        Map<String, Integer> needs = needs(kingdom);
        if (!needs.isEmpty()) {
            Map<String, Integer> shortages = MaterialRequests.shortages(needs, indexed);
            append(text, "shortages (project and request needs minus indexed) " + (shortages.isEmpty() ? "none" : shortages));
        }
        if (!indexed.isEmpty()) append(text, "surplus (indexed, needed by no project or request) " + MaterialRequests.surplus(needs, indexed, MAX_SURPLUS_ITEMS));
        if (economy != null && !economy.requests.isEmpty()) {
            StringBuilder requests = new StringBuilder("requests: ");
            economy.requests.forEach((id, request) -> requests.append(request.summary(id)).append(", "));
            append(text, requests.substring(0, requests.length() - 2));
        }
        if (economy != null && !economy.routes.isEmpty()) append(text, "routes " + economy.routes);
        if (storage != null) {
            String history = storage.historySummary();
            if (!history.isEmpty()) append(text, "indexed stock change by day (production, consumption and hauling to uncounted places) " + history);
            storage.sites.forEach((name, site) -> {
                if (!site.deposited().isEmpty() || !site.withdrawn().isEmpty())
                    append(text, name + " ledger in " + site.deposited() + " out " + site.withdrawn());
            });
            if (!storage.transfers().isEmpty()) append(text, "recent transfers: " + String.join(" | ", storage.transfers()));
        }
        return text.toString();
    }

    /** Live recipes for the largest shortages, so the King can trace them back to raw materials. */
    public static String production(ObservationContext context) {
        KingdomState kingdom = context.kingdom();
        Map<String, Integer> needs = needs(kingdom);
        if (needs.isEmpty()) return "";
        Map<String, Integer> indexed = kingdom.construction == null ? Map.of() : kingdom.construction.storage().totals();
        StringBuilder text = new StringBuilder();
        MaterialRequests.shortages(needs, indexed).entrySet().stream()
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(MAX_RECIPE_ITEMS)
            .forEach(entry -> recipe(context, entry.getKey()).ifPresent(answer ->
                append(text, entry.getValue() + " short -> " + (answer.length() > MAX_RECIPE_CHARACTERS ? answer.substring(0, MAX_RECIPE_CHARACTERS) : answer))));
        return text.toString();
    }

    /** How the item is made, or empty when it is not a known item or has no recipe. */
    private static java.util.Optional<String> recipe(ObservationContext context, String item) {
        String term = "recipe:" + item;
        return com.swishhyy.artificialsovereignty.knowledge.KnowledgeQuery.parse(term).flatMap(query -> {
            try {
                return java.util.Optional.of(RecipeKnowledge.answer(context.server(), query, term));
            } catch (IllegalArgumentException unknownItem) {
                return java.util.Optional.empty();
            }
        });
    }

    public static String economy(ObservationContext context) {
        KingdomState kingdom = context.kingdom();
        EconomyRecords economy = kingdom.economy;
        StringBuilder text = new StringBuilder();
        if (economy != null && economy.currency != null)
            append(text, "your currency " + economy.currency.name() + " = 1 " + Materials.key(economy.currency.item()));
        context.kingdoms().forEach((id, other) -> {
            if (other != kingdom && !other.collapsed && other.economy != null && other.economy.currency != null)
                append(text, id + " currency " + other.economy.currency.name() + " = 1 " + Materials.key(other.economy.currency.item()));
        });
        Map<String, Integer> reserves = kingdom.construction == null ? Map.of() : kingdom.construction.storage().reserves();
        if (!reserves.isEmpty()) append(text, "reserves in treasury storage " + reserves);
        if (economy == null) return text.toString();
        long day = context.day();
        int maxDays = EconomySettings.active().wageBackpayDays();
        var management = kingdom.management;
        economy.wages.forEach((department, wage) -> {
            var members = management == null || management.departments.get(department) == null ? java.util.List.<String>of()
                : management.departments.get(department).members;
            int owed = members.stream().mapToInt(member -> economy.wageDaysOwed(member, department, day, maxDays)).sum() * wage.count();
            append(text, "wage " + department + " " + wage.count() + " " + Materials.key(wage.item()) + "/day for " + members.size()
                + " members, " + owed + " owed (treasury holds " + reserves.getOrDefault(Materials.key(wage.item()), 0) + ")");
        });
        economy.budgets.forEach((department, limits) -> {
            Map<String, Integer> left = new TreeMap<>();
            limits.forEach((item, limit) -> left.put(item, economy.budgetRemaining(department, item, day)));
            append(text, "budget " + department + " per day " + limits + ", left today " + left);
        });
        if (!economy.embargo.isEmpty()) append(text, "your embargo " + economy.embargo);
        return text.toString();
    }

    public static String trade(ObservationContext context) {
        StringBuilder text = new StringBuilder();
        if (context.kingdom().economy != null) text.append(context.kingdom().economy.trades.summary());
        context.kingdoms().forEach((id, other) -> {
            if (other != context.kingdom() && !other.collapsed && other.economy != null && !other.economy.trades.offerAccepts.isEmpty())
                append(text, id + " offers taken " + other.economy.trades.offerAccepts);
        });
        return text.toString();
    }

    /** Deals this kingdom is party to, wherever they are stored. */
    public static String deals(ObservationContext context) {
        String self = context.kingId();
        long day = context.day();
        int proposalDays = EconomySettings.active().dealProposalDays();
        StringBuilder text = new StringBuilder();
        context.kingdoms().forEach((id, kingdom) -> {
            if (kingdom.economy == null) return;
            kingdom.economy.deals.forEach((dealId, deal) -> {
                if (deal.isParty(self)) append(text, deal.summary(deal.proposer + ":" + dealId, day, proposalDays)
                    + (Deal.PROPOSED.equals(deal.status) && self.equals(deal.counterparty) ? " (awaiting your answer)" : ""));
            });
        });
        return text.toString();
    }

    /** Items still missing from unfinished projects plus open storage request amounts, by short item key. */
    static Map<String, Integer> needs(KingdomState kingdom) {
        Map<String, Integer> needs = new TreeMap<>();
        if (kingdom.construction != null)
            for (ConstructionProject project : kingdom.construction.projects.values())
                if (!project.complete) project.missing.forEach((item, count) -> needs.merge(Materials.key(item), count, Integer::sum));
        // Requests into a project's storage are already counted in that project's missing blocks.
        if (kingdom.economy != null) MaterialRequests.outstanding(kingdom.economy.requests.entrySet().stream()
                .filter(entry -> !entry.getValue().to.startsWith("project:"))
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)))
            .forEach((item, count) -> needs.merge(item, count, Integer::sum));
        return needs;
    }

    private static void append(StringBuilder text, String part) {
        if (!text.isEmpty()) text.append("; ");
        text.append(part);
    }
}
