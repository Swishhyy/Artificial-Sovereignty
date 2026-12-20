package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.economy.Deal;
import com.swishhyy.artificialsovereignty.economy.DealsField;
import com.swishhyy.artificialsovereignty.economy.EconomyField;
import com.swishhyy.artificialsovereignty.economy.EconomyRecords;
import com.swishhyy.artificialsovereignty.economy.EconomySettings;
import com.swishhyy.artificialsovereignty.economy.MaterialRequest;
import com.swishhyy.artificialsovereignty.economy.TradeBook;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.logistics.MaterialRequests;
import com.swishhyy.artificialsovereignty.logistics.RequestsField;
import com.swishhyy.artificialsovereignty.logistics.RoutesField;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class LogisticsEconomyWave3Test {
    private static StorageRegistry registry() {
        StorageRegistry registry = new StorageRegistry();
        registry.register("depot", 0, 64, 0, "minecraft:overworld", "general");
        registry.register("vault", 4, 64, 0, "minecraft:overworld", StorageRegistry.TREASURY);
        return registry;
    }

    @Test void storageCountsRecordFreeSlotsAndDetectOutsideChanges() {
        StorageRegistry registry = registry();
        assertTrue(registry.observe("depot", Map.of("minecraft:bread", 10), 20, 1).isEmpty(), "first count has nothing to compare");
        assertEquals(Map.of(), registry.observe("depot", Map.of("bread", 10), 20, 1));
        assertEquals(Map.of("bread", -4, "dirt", 3), registry.observe("depot", Map.of("bread", 6, "dirt", 3), 19, 2));
        assertTrue(registry.summary(2).contains("19 free slots"));
    }

    @Test void citizenTransfersFillTheLedgerAndRecentListWithoutLookingLikeTheft() {
        StorageRegistry registry = registry();
        registry.observe("depot", Map.of("bread", 10), 20, 1);
        registry.recordTransfer("depot", Map.of("bread", 4), 20, 1, "bread", -6, "citizen ab took 6 bread from depot");
        registry.recordTransfer("depot", Map.of("bread", 9), 20, 1, "bread", 5, "citizen ab put 5 bread into depot");
        assertEquals(Map.of("bread", 6), registry.sites.get("depot").withdrawn());
        assertEquals(Map.of("bread", 5), registry.sites.get("depot").deposited());
        assertEquals(2, registry.transfers().size());
        assertTrue(registry.observe("depot", Map.of("bread", 9), 20, 1).isEmpty(), "own transfers are re-counted, not flagged");
        for (int i = 0; i < StorageRegistry.MAX_TRANSFERS + 5; i++)
            registry.recordTransfer("depot", Map.of("bread", 9), 20, 1, "bread", 1, "line " + i);
        assertEquals(StorageRegistry.MAX_TRANSFERS, registry.transfers().size());
        assertTrue(registry.transfers().getLast().endsWith("line " + (StorageRegistry.MAX_TRANSFERS + 4)));
    }

    @Test void historyKeepsBoundedDailySnapshotsAndReportsDeltasNewestFirst() {
        StorageRegistry registry = registry();
        registry.record("depot", Map.of("wheat", 10), 1);
        registry.record("depot", Map.of("wheat", 4, "bread", 2), 2);
        registry.record("depot", Map.of("wheat", 4, "bread", 2), 3);
        assertEquals("day 3: no change; day 2: bread +2, wheat -6", registry.historySummary());
        for (long day = 4; day < 20; day++) registry.record("depot", Map.of("wheat", (int) day), day);
        assertEquals(StorageRegistry.HISTORY_DAYS, registry.history().size());
        assertEquals(19L, registry.history().lastKey());
    }

    @Test void reservesCountOnlyIntactTreasuryStorage() {
        StorageRegistry registry = registry();
        registry.record("depot", Map.of("gold_nugget", 5), 1);
        registry.record("vault", Map.of("gold_nugget", 40), 1);
        assertEquals(Map.of("gold_nugget", 40), registry.reserves());
        assertEquals(Map.of("gold_nugget", 45), registry.totals());
        registry.markDestroyed("vault", 2);
        assertTrue(registry.reserves().isEmpty());
    }

    @Test void requestsOrderByPriorityThenAgeAndShortagesCompareNeedsToStock() {
        Map<String, MaterialRequest> requests = new LinkedHashMap<>();
        requests.put("late", request("minecraft:cobblestone", 100, 0, 5, 3));
        requests.put("early", request("minecraft:cobblestone", 50, 0, 5, 1));
        requests.put("low", request("minecraft:oak_log", 20, 0, 0, 0));
        requests.put("done", request("minecraft:dirt", 10, 10, 50, 0));
        assertEquals("early", MaterialRequests.next(requests));
        requests.get("early").delivered = 50;
        assertEquals("late", MaterialRequests.next(requests));
        assertEquals(Map.of("cobblestone", 100, "oak_log", 20), MaterialRequests.outstanding(requests));
        Map<String, Integer> stock = Map.of("cobblestone", 30, "oak_log", 25, "bread", 9, "dirt", 2);
        assertEquals(Map.of("cobblestone", 70), MaterialRequests.shortages(MaterialRequests.outstanding(requests), stock));
        assertEquals(List.of("bread", "dirt"), List.copyOf(MaterialRequests.surplus(MaterialRequests.outstanding(requests), stock, 8).keySet()));
        assertNull(MaterialRequests.next(Map.of("done", requests.get("done"))));
    }

    private static MaterialRequest request(String item, int count, int delivered, int priority, long day) {
        MaterialRequest request = new MaterialRequest();
        request.item = item;
        request.count = count;
        request.delivered = delivered;
        request.priority = priority;
        request.createdDay = day;
        request.to = "depot";
        return request;
    }

    @Test void budgetsAreUnlimitedUntilDefinedThenDailyPerDepartment() {
        EconomyRecords economy = new EconomyRecords();
        assertEquals(Integer.MAX_VALUE, economy.budgetRemaining("builders", "oak_planks", 1));
        economy.budgets.put("builders", Map.of("oak_planks", 64));
        assertEquals(64, economy.budgetRemaining("builders", "oak_planks", 1));
        assertEquals(0, economy.budgetRemaining("builders", "iron_ingot", 1));
        assertEquals(0, economy.budgetRemaining("miners", "oak_planks", 1));
        assertEquals(0, economy.budgetRemaining(null, "oak_planks", 1));
        economy.spend("builders", "oak_planks", 40, 1);
        assertEquals(24, economy.budgetRemaining("builders", "oak_planks", 1));
        assertEquals(64, economy.budgetRemaining("builders", "oak_planks", 2), "budgets reset each day");
    }

    @Test void wagesAccrueDailyCapAtBackpayAndForgiveOlderDays() {
        EconomyRecords economy = new EconomyRecords();
        assertEquals(0, economy.wageDaysOwed("c1", "builders", 10, 7));
        economy.wages.put("builders", new EconomyRecords.Wage("minecraft:gold_nugget", 2, 10));
        assertEquals(0, economy.wageDaysOwed("c1", "builders", 10, 7));
        assertEquals(3, economy.wageDaysOwed("c1", "builders", 13, 7));
        economy.paidWages("c1", "builders", 13, 2, 7);
        assertEquals(1, economy.wageDaysOwed("c1", "builders", 13, 7));
        assertEquals(7, economy.wageDaysOwed("c1", "builders", 40, 7));
        economy.paidWages("c1", "builders", 40, 7, 7);
        assertEquals(0, economy.wageDaysOwed("c1", "builders", 40, 7), "days beyond the backpay window are forgiven");
    }

    @Test void oldEmbargoesMoveIntoSanctionsOnLoad() {
        var kingdom = new com.swishhyy.artificialsovereignty.world.KingdomState();
        kingdom.economy().embargo = new java.util.ArrayList<>(List.of("king:north", "player:Steve"));
        kingdom.relations().foreign().sanctions.add("king:north");
        com.swishhyy.artificialsovereignty.world.diplomacy.LegacySanctions.migrate("k", kingdom);
        var foreign = kingdom.relations().foreign();
        assertEquals(List.of("king:north", "player:Steve"), foreign.sanctions);
        assertTrue(foreign.sanctioned("king:north"));
        assertFalse(foreign.sanctioned("king:south"));
        assertTrue(foreign.sanctionsPlayer("Steve", "uuid-1"));
        assertFalse(foreign.sanctionsPlayer("Alex", "uuid-2"));
        assertNull(kingdom.economy().embargo, "the legacy list is cleared so it is not saved again");
        com.swishhyy.artificialsovereignty.world.diplomacy.LegacySanctions.migrate("k", kingdom);
        assertEquals(2, foreign.sanctions.size());
    }

    @Test void adoptingSanctionsStopsAtTheLimit() {
        var foreign = new com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs();
        var subjects = new java.util.ArrayList<String>();
        for (int i = 0; i < com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs.MAX_SANCTIONS + 3; i++) subjects.add("king:k" + i);
        assertEquals(3, foreign.adopt(subjects));
        assertEquals(com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs.MAX_SANCTIONS, foreign.sanctions.size());
    }

    @Test void scheduledDealsTrackDueDeliveriesAndReportEachBreachOnce() {
        Deal tribute = new Deal();
        tribute.proposer = "vassal";
        tribute.counterparty = "lord";
        tribute.give = "minecraft:iron_ingot";
        tribute.quantity = 8;
        tribute.times = 3;
        tribute.everyDays = 7;
        assertFalse(tribute.deliverable(0), "not deliverable before acceptance");
        tribute.status = Deal.ACCEPTED;
        tribute.acceptedDay = 10;
        assertTrue(tribute.deliverable(10));
        tribute.delivered(10);
        assertFalse(tribute.deliverable(12), "cannot run ahead of the schedule");
        assertEquals(0, tribute.newlyMissed(16));
        assertTrue(tribute.deliverable(17));
        assertEquals(0, tribute.missed(17));
        assertEquals(1, tribute.missed(24));
        assertEquals(1, tribute.newlyMissed(24));
        assertEquals(0, tribute.newlyMissed(25), "a breach is reported once");
        tribute.delivered(25);
        assertEquals(0, tribute.newlyMissed(26));
        tribute.delivered(31);
        assertEquals(Deal.COMPLETED, tribute.status);
        assertTrue(tribute.summary("vassal:t", 31, 5).contains("delivered 3/3"));
        assertTrue(tribute.terms().contains("lord gives nothing"));
    }

    @Test void unscheduledDealsAreDueAtOnceAndProposalsExpire() {
        Deal deal = new Deal();
        deal.proposer = "a";
        deal.counterparty = "b";
        deal.give = "minecraft:wheat";
        deal.quantity = 32;
        deal.receive = "minecraft:iron_ingot";
        deal.price = 4;
        deal.times = 2;
        deal.proposedDay = 1;
        assertFalse(deal.expired(6, 5));
        assertTrue(deal.expired(7, 5));
        deal.status = Deal.ACCEPTED;
        assertEquals(2, deal.dueBy(1));
        assertEquals(0, deal.missed(100), "unscheduled deals never breach by date");
        assertEquals("b", deal.other("a"));
        assertTrue(deal.isParty("b"));
        assertFalse(deal.isParty("c"));
    }

    @Test void tradeBookTotalsFlowsPerPartnerAndBoundsRecentTrades() {
        TradeBook book = new TradeBook();
        book.record(1, "king:b", "wheat", 32, "iron_ingot", 4, "offer x");
        book.record(2, "king:b", "wheat", 16, null, 0, "deal a:t");
        book.offerAccepted("x");
        book.offerAccepted("x");
        assertEquals(Map.of("wheat", 48), book.partners.get("king:b").exports);
        assertEquals(Map.of("iron_ingot", 4), book.partners.get("king:b").imports);
        assertEquals(2, book.offerAccepts.get("x"));
        assertTrue(book.summary().contains("received nothing"));
        for (int i = 0; i < TradeBook.MAX_RECENT + 3; i++) book.record(3, "player:p" + i, "bread", 1, "emerald", 1, "offer y");
        assertEquals(TradeBook.MAX_RECENT, book.recent.size());
        assertEquals(TradeBook.MAX_PARTNERS, book.partners.size());
    }

    @Test void economyFieldParsesEachKeyAndRejectsBadInput() {
        var orders = EconomyField.parse(JsonParser.parseString("""
            {"currency":{"name":"crown","item":"minecraft:gold_nugget"},"wages":{"builders":{"item":"currency","count":2},"old":""},
             "budgets":{"builders":{"minecraft:oak_planks":64}}}"""));
        assertTrue(orders.currencySet());
        assertEquals("crown", orders.currency().name());
        assertEquals(2, orders.wages().get("builders").count());
        assertTrue(orders.wages().containsKey("old") && orders.wages().get("old") == null);
        assertEquals(64, orders.budgets().get("builders").get("minecraft:oak_planks"));
        var withdraw = EconomyField.parse(JsonParser.parseString("{\"currency\":\"\"}"));
        assertTrue(withdraw.currencySet());
        assertNull(withdraw.currency());
        assertNull(withdraw.wages());
        assertThrows(IllegalArgumentException.class, () -> EconomyField.parse(JsonParser.parseString("{\"currency\":{\"name\":\"c\",\"item\":\"currency\"}}")));
        assertThrows(IllegalArgumentException.class, () -> EconomyField.parse(JsonParser.parseString("{\"wages\":{\"b\":{\"item\":\"bread\",\"count\":999}}}")));
        var merged = assertThrows(IllegalArgumentException.class, () -> EconomyField.parse(JsonParser.parseString("{\"embargo\":[\"king:north\"]}")));
        assertTrue(merged.getMessage().contains("foreign"), "the King is told embargoes are now sanctions");
        assertThrows(IllegalArgumentException.class, () -> EconomyField.parse(JsonParser.parseString("{\"tax\":1}")));
    }

    @Test void dealsFieldParsesProposalsAndReferences() {
        var orders = DealsField.parse(JsonParser.parseString("""
            {"propose":{"tribute":{"to":"lord","give":"minecraft:iron_ingot","quantity":8,"times":3,"everyDays":7}},
             "accept":["north:grain"],"cancel":["own"]}"""));
        var tribute = orders.propose().getFirst();
        assertEquals("lord", tribute.to());
        assertNull(tribute.receive());
        assertEquals(0, tribute.price());
        assertEquals(7, tribute.everyDays());
        assertEquals(List.of("north:grain"), orders.accept());
        assertEquals(Map.entry("north", "grain"), DealsField.split("north:grain", "me"));
        assertEquals(Map.entry("me", "own"), DealsField.split("own", "me"));
        assertThrows(IllegalArgumentException.class, () -> DealsField.parse(JsonParser.parseString("{\"propose\":{\"x\":{\"to\":\"b\"}}}")));
        assertThrows(IllegalArgumentException.class, () -> DealsField.parse(JsonParser.parseString(
            "{\"propose\":{\"x\":{\"to\":\"b\",\"give\":\"bread\",\"quantity\":1,\"everyDays\":99}}}")));
        assertThrows(IllegalArgumentException.class, () -> DealsField.parse(JsonParser.parseString("{\"accept\":[\"bad ref\"]}")));
    }

    @Test void requestAndRouteFieldsValidateShapeAndBounds() {
        var requests = RequestsField.parse(JsonParser.parseString(
            "{\"stone\":{\"item\":\"minecraft:cobblestone\",\"count\":128,\"to\":\"project:hall\",\"from\":\"quarry\",\"priority\":5},\"old\":\"\"}"));
        assertEquals("project:hall", requests.get("stone").to());
        assertNull(requests.get("old"));
        assertThrows(IllegalArgumentException.class, () -> RequestsField.parse(JsonParser.parseString(
            "{\"x\":{\"item\":\"stone\",\"count\":0,\"to\":\"depot\"}}")));
        var routes = RoutesField.parse(JsonParser.parseString("{\"north\":[\"farm\",\"bridge\",\"town\"],\"old\":\"\"}"));
        assertEquals(List.of("farm", "bridge", "town"), routes.get("north"));
        assertNull(routes.get("old"));
        assertThrows(IllegalArgumentException.class, () -> RoutesField.parse(JsonParser.parseString("{\"short\":[\"farm\"]}")));
    }

    @Test void economySettingsDefaultAndValidate(@TempDir Path directory) throws Exception {
        EconomySettings defaults = EconomySettings.load(directory);
        assertTrue(defaults.allowCurrencies());
        assertTrue(defaults.allowDeals());
        assertEquals(7, defaults.wageBackpayDays());
        Files.writeString(directory.resolve(EconomySettings.FILE_NAME), "{\"allowDeals\":false}");
        EconomySettings partial = EconomySettings.load(directory);
        assertFalse(partial.allowDeals());
        assertEquals(5, partial.dealProposalDays());
        assertThrows(IllegalArgumentException.class, () -> new EconomySettings(true, true, 0, 5).validate());
    }

    @Test void newFieldsAndPrimitivesAreAdvertised() {
        for (String field : List.of(RequestsField.NAME, RoutesField.NAME, EconomyField.NAME, DealsField.NAME))
            assertNotNull(DecisionFields.get(field), field);
        for (String primitive : List.of("deliver_request", "follow_route", "collect_wages", "deliver_to_king"))
            assertTrue(PrimitiveCatalog.contains(primitive), primitive);
    }

    @Test void economyRecordsPersistAndOldSavesLoadWithoutThem(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("state.json");
        var kingdom = new KingdomState();
        EconomyRecords economy = kingdom.economy();
        economy.currency = new EconomyRecords.Currency("crown", "minecraft:gold_nugget");
        economy.wages.put("builders", new EconomyRecords.Wage("minecraft:gold_nugget", 2, 3));
        economy.routes.put("north", List.of("farm", "town"));
        Deal deal = new Deal();
        deal.proposer = "k";
        deal.counterparty = "other";
        deal.give = "minecraft:wheat";
        deal.quantity = 8;
        economy.deals.put("grain", deal);
        economy.trades.record(1, "king:other", "wheat", 8, null, 0, "deal k:grain");
        WorldStateStore.save(file, Map.of("k", kingdom), 1_000);
        var loaded = WorldStateStore.load(file, 2_000).kingdoms().get("k").economy();
        assertEquals("crown", loaded.currency.name());
        assertEquals(3, loaded.wages.get("builders").sinceDay());
        assertEquals(List.of("farm", "town"), loaded.routes.get("north"));
        assertEquals(Deal.PROPOSED, loaded.deals.get("grain").status);
        assertEquals(Map.of("wheat", 8), loaded.trades.partners.get("king:other").exports);

        Files.writeString(file, "{\"formatVersion\":2,\"kingdoms\":{\"old\":{\"kingUuid\":null}}}");
        var old = WorldStateStore.load(file, 3_000).kingdoms().get("old");
        assertNull(old.economy);
        assertTrue(old.economy().deals.isEmpty());

        Files.writeString(file, "{\"formatVersion\":2,\"kingdoms\":{\"wave3\":{\"economy\":{\"embargo\":[\"king:north\"]}}}}");
        var embargoing = WorldStateStore.load(file, 4_000).kingdoms().get("wave3");
        assertTrue(embargoing.relations().foreign().sanctioned("king:north"), "a wave-3 embargo loads as a sanction");
        assertFalse(WorldStateStore.serialize(Map.of("wave3", embargoing)).contains("embargo"));
    }
}
