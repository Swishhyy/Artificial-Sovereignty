package com.swishhyy.artificialsovereignty;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.JusticeOrders;
import com.swishhyy.artificialsovereignty.governance.PlayerLedger;
import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.governance.TreatyBook;
import com.swishhyy.artificialsovereignty.governance.TreatyOrders;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class GovernanceRecordsTest {
    private static final String ALICE = "00000000-0000-0000-0000-00000000000a";

    @Test void ledgerKeepsTotalsWhenRecentFactsTrim() {
        var ledger = new PlayerLedger();
        for (int day = 0; day < PlayerLedger.RECENT_FACTS + 5; day++) ledger.record(ALICE, "Alice", day, "entered", "");
        ledger.record(ALICE, "Alicia", 20, "broke_block", "x".repeat(200));
        var record = ledger.get(ALICE);
        assertEquals(PlayerLedger.RECENT_FACTS + 5, record.counts.get("entered"));
        assertEquals(PlayerLedger.RECENT_FACTS, record.recent.size());
        assertEquals("Alicia", record.name);
        assertEquals(0, record.firstDay);
        assertEquals(20, record.lastDay);
        assertEquals(PlayerLedger.MAX_DETAIL, record.recent.getLast().detail().length());
        assertThrows(IllegalArgumentException.class, () -> ledger.record(ALICE, "Alice", 1, "liked", ""));
    }

    @Test void ledgerEvictsLeastRecentlyActivePlayer() {
        var ledger = new PlayerLedger();
        ledger.record("stale", "Stale", 1, "entered", "");
        for (int i = 0; i < PlayerLedger.MAX_PLAYERS - 1; i++) ledger.record("p" + i, "P" + i, 10, "entered", "");
        ledger.record("new", "New", 11, "traded", "");
        assertEquals(PlayerLedger.MAX_PLAYERS, ledger.size());
        assertNull(ledger.get("stale"));
        assertTrue(ledger.summary(1, 1).startsWith("New player:new"));
    }

    @Test void justiceCountsRepeatOffensesAndPardonsWithoutErasingHistory() {
        var justice = new Justice();
        for (int i = 0; i < Justice.RECENT_OFFENSES + 2; i++)
            justice.record(ALICE, "Alice", new Justice.Offense(i, "no_sprint", "sprint", 2, "fine"));
        justice.record(ALICE, "Alice", new Justice.Offense(13, "no_theft", "block_break", 4, "wanted"));
        justice.demandFine(ALICE, 200, 1);
        justice.demandFine(ALICE, 200, 1);
        justice.declareWanted(ALICE, 15);
        var record = justice.get(ALICE);
        assertEquals(Justice.RECENT_OFFENSES + 2, record.lawCounts.get("no_sprint"));
        assertEquals(Justice.RECENT_OFFENSES + 3, record.total);
        assertEquals(4, record.maxSeverity);
        assertEquals(Justice.MAX_FINE_OWED, justice.fineOwed(ALICE));
        assertTrue(justice.wanted(ALICE, 15));
        assertFalse(justice.wanted(ALICE, 16));
        assertEquals(ALICE, justice.resolve("alice"));
        assertEquals(ALICE, justice.resolve("player:" + ALICE));
        assertNull(justice.resolve("Bob"));
        justice.pardon(ALICE);
        assertFalse(justice.wanted(ALICE, 14));
        assertEquals(0, justice.fineOwed(ALICE));
        assertEquals(Justice.RECENT_OFFENSES + 3, justice.get(ALICE).total);
        justice.clear(ALICE);
        assertNull(justice.get(ALICE));
        assertThrows(IllegalArgumentException.class, () -> JusticeOrders.resolve(justice, List.of("Alice")));
    }

    private static Map<String, TreatyBook> books(String... kings) {
        Map<String, TreatyBook> books = new HashMap<>();
        for (String king : kings) books.put(king, new TreatyBook());
        return books;
    }

    private static TreatyOrders orders(String json) {
        return TreatyOrders.parse(JsonParser.parseString(json));
    }

    @Test void treatyBecomesActiveOnlyWhenPartnerAccepts() {
        var books = books("a", "b");
        var notices = orders("{\"propose\":[{\"id\":\"pact\",\"with\":\"b\",\"terms\":\"No raids\",\"expiresDay\":30}]}")
            .execute("a", 5, books::get);
        assertEquals("b", notices.getFirst().to());
        assertEquals(Treaty.Status.PROPOSED, books.get("b").get("a:pact").status);
        assertThrows(IllegalArgumentException.class, () -> orders("{\"accept\":[\"a:pact\"]}").execute("a", 6, books::get));
        orders("{\"accept\":[\"a:pact\"]}").execute("b", 6, books::get);
        assertEquals(Treaty.Status.ACTIVE, books.get("a").get("a:pact").status);
        assertEquals(Treaty.Status.ACTIVE, books.get("b").get("a:pact").status);
        assertThrows(IllegalArgumentException.class, () -> orders("{\"reject\":[\"a:pact\"]}").execute("b", 7, books::get));
    }

    @Test void breakingIsRecordedInBothHistories() {
        var books = books("a", "b");
        orders("{\"propose\":[{\"id\":\"pact\",\"with\":\"b\",\"terms\":\"Share iron\"}]}").execute("a", 1, books::get);
        orders("{\"accept\":[\"a:pact\"]}").execute("b", 2, books::get);
        orders("{\"break\":[\"a:pact\"]}").execute("b", 3, books::get);
        for (String king : List.of("a", "b")) {
            assertEquals(Treaty.Status.BROKEN, books.get(king).get("a:pact").status);
            assertEquals("b", books.get(king).get("a:pact").brokenBy);
            assertTrue(books.get(king).history().getLast().contains("b broke treaty a:pact"));
        }
        assertThrows(IllegalArgumentException.class, () -> orders("{\"break\":[\"a:pact\"]}").execute("a", 4, books::get));
    }

    @Test void validatingOnCopiesLeavesBooksUntouched() {
        var books = books("a", "b");
        orders("{\"propose\":[{\"id\":\"pact\",\"with\":\"b\",\"terms\":\"Peace\"}]}").execute("a", 1, books::get);
        var invalid = orders("{\"accept\":[\"a:pact\"],\"reject\":[\"a:pact\"]}");
        Map<String, TreatyBook> drafts = new HashMap<>();
        assertThrows(IllegalArgumentException.class, () -> invalid.execute("b", 2, id -> drafts.computeIfAbsent(id, k -> books.get(k).copy())));
        assertEquals(Treaty.Status.PROPOSED, books.get("a").get("a:pact").status);
        assertEquals(Treaty.Status.PROPOSED, books.get("b").get("a:pact").status);
    }

    @Test void proposalsAreBoundedAndNeedAStandingPartner() {
        var books = books("a", "b");
        for (int i = 0; i < TreatyBook.MAX_OPEN_PROPOSALS_PER_PAIR; i++)
            orders("{\"propose\":[{\"id\":\"p" + i + "\",\"with\":\"b\",\"terms\":\"t\"}]}").execute("a", 1, books::get);
        assertThrows(IllegalArgumentException.class, () ->
            orders("{\"propose\":[{\"id\":\"extra\",\"with\":\"b\",\"terms\":\"t\"}]}").execute("a", 1, books::get));
        assertThrows(IllegalArgumentException.class, () ->
            orders("{\"propose\":[{\"id\":\"x\",\"with\":\"gone\",\"terms\":\"t\"}]}").execute("a", 1, books::get));
        assertThrows(IllegalArgumentException.class, () ->
            orders("{\"propose\":[{\"id\":\"x\",\"with\":\"a\",\"terms\":\"t\"}]}").execute("a", 1, books::get));
        assertThrows(IllegalArgumentException.class, () ->
            orders("{\"propose\":[{\"id\":\"x\",\"with\":\"b\",\"terms\":\"t\",\"expiresDay\":1}]}").execute("a", 1, books::get));
    }

    @Test void expiryEndsLapsedProposalsAndActiveTreatiesOncePerDay() {
        var books = books("a", "b");
        orders("{\"propose\":[{\"id\":\"old\",\"with\":\"b\",\"terms\":\"t\"},{\"id\":\"pact\",\"with\":\"b\",\"terms\":\"t\",\"expiresDay\":12}]}")
            .execute("a", 1, books::get);
        orders("{\"accept\":[\"a:pact\"]}").execute("b", 2, books::get);
        TreatyBook book = books.get("b");
        assertTrue(book.expire(1 + TreatyBook.PROPOSAL_DAYS).isEmpty());
        assertEquals(List.of("a:old"), book.expire(2 + TreatyBook.PROPOSAL_DAYS).stream().map(Treaty::key).toList());
        assertTrue(book.expire(12).isEmpty());
        assertEquals(Treaty.Status.ACTIVE, book.get("a:pact").status);
        assertEquals(List.of("a:pact"), book.expire(13).stream().map(Treaty::key).toList());
        assertTrue(book.expire(13).isEmpty());
        assertEquals(Treaty.Status.EXPIRED, book.get("a:pact").status);
        assertThrows(IllegalArgumentException.class, () -> orders("{\"break\":[\"a:pact\"]}").execute("b", 14, books::get));
    }

    @Test void decisionFieldsAreValidatedStrictly() {
        assertDoesNotThrow(() -> KingDecision.parse("{\"justice\":{\"pardon\":[\"Alice\"],\"clear\":[\"player:" + ALICE + "\"]}}"));
        assertDoesNotThrow(() -> KingDecision.parse("{\"treaties\":{\"propose\":[{\"id\":\"p1\",\"with\":\"king_2\",\"terms\":\"Peace\",\"expiresDay\":40}],\"accept\":[\"king_2:x\"]}}"));
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"justice\":{\"execute\":[\"Alice\"]}}"));
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"justice\":{\"pardon\":\"Alice\"}}"));
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"treaties\":{\"propose\":[{\"id\":\"p1\",\"with\":\"k\",\"terms\":\"" + "x".repeat(301) + "\"}]}}"));
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"treaties\":{\"propose\":[{\"id\":\"p 1\",\"with\":\"k\",\"terms\":\"t\"}]}}"));
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"treaties\":{\"propose\":[{\"id\":\"p1\",\"with\":\"k\",\"terms\":\"t\",\"expiresDay\":1.5}]}}"));
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"treaties\":{\"accept\":[\"no-separator\"]}}"));
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"treaties\":{\"accept\":[\"a:1\",\"a:2\",\"a:3\",\"a:4\",\"a:5\"]}}"));
    }

    @Test void enforcementSupportsFinesAndWantedWithinBounds() {
        var government = new Government();
        government.setLaw("no_theft", "Do not break our blocks");
        government.setEnforcement("no_theft", new Government.Enforcement("block_break", "fine", false, 3, 5, 0));
        government.setEnforcement("no_theft", new Government.Enforcement("block_break", "wanted", false, 0, 0, 7));
        assertEquals(1, government.enforcement.get("no_theft").effectiveSeverity());
        assertThrows(IllegalArgumentException.class, () -> government.setEnforcement("no_theft", new Government.Enforcement("block_break", "fine", false)));
        assertThrows(IllegalArgumentException.class, () -> government.setEnforcement("no_theft", new Government.Enforcement("block_break", "wanted", false, 1, 0, 31)));
        assertThrows(IllegalArgumentException.class, () -> government.setEnforcement("no_theft", new Government.Enforcement("block_break", "warn", false, 6, 0, 0)));
        var legacy = new Gson().fromJson("{\"event\":\"entry\",\"response\":\"warn\",\"membersExempt\":true}", Government.Enforcement.class);
        assertEquals(1, legacy.effectiveSeverity());
    }

    @Test void playerRelationshipsAcceptNameOrUuid() {
        var government = new Government();
        government.setRelationship("player:Alice", "hostile");
        assertTrue(government.hostileToPlayer("Alice", ALICE));
        government.setRelationship("player:" + ALICE, "peaceful");
        assertFalse(government.hostileToPlayer("Alice", ALICE));
        assertEquals("peaceful", government.playerStance("Renamed", ALICE));
        government.setRelationship("player:" + ALICE, "hostile");
        assertTrue(government.hostileToPlayer("Renamed", ALICE));
    }

    @Test void civicRecordsSurviveSaveAndOldSavesStartEmpty() {
        var gson = new Gson();
        var state = new KingdomState();
        state.civic().reputation.record(ALICE, "Alice", 3, "donated", "4 minecraft:bread");
        state.civic().justice.record(ALICE, "Alice", new Justice.Offense(3, "law", "harm", 2, "wanted"));
        Map<String, TreatyBook> books = Map.of("a", state.civic().treaties, "b", new TreatyBook());
        orders("{\"propose\":[{\"id\":\"pact\",\"with\":\"b\",\"terms\":\"t\",\"expiresDay\":9}]}").execute("a", 3, books::get);
        var loaded = gson.fromJson(gson.toJson(state), KingdomState.class);
        assertEquals(1, loaded.civic().reputation.get(ALICE).counts.get("donated"));
        assertEquals(1, loaded.civic().justice.get(ALICE).lawCounts.get("law"));
        assertEquals(9L, loaded.civic().treaties.get("a:pact").expiresDay);
        assertEquals(Treaty.Status.PROPOSED, loaded.civic().treaties.get("a:pact").status);
        var old = gson.fromJson("{\"objective\":\"old\",\"civic\":null}", KingdomState.class);
        assertNotNull(old.civic());
        assertEquals(0, old.civic().reputation.size());
    }

    @Test void sharedNamesAreRefusedRatherThanGuessed() {
        var justice = new Justice();
        justice.record("00000000-0000-0000-0000-00000000000a", "Sam", new Justice.Offense(1, "law", "harm", 1, "warn"));
        justice.record("00000000-0000-0000-0000-00000000000b", "Sam", new Justice.Offense(2, "law", "harm", 1, "warn"));
        var error = assertThrows(IllegalArgumentException.class, () -> justice.resolve("Sam"));
        assertTrue(error.getMessage().contains("player:00000000-0000-0000-0000-00000000000a"));
        assertEquals("00000000-0000-0000-0000-00000000000b", justice.resolve("player:00000000-0000-0000-0000-00000000000b"));
    }
}
