package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.behavior.PrimitiveCatalog;
import com.swishhyy.artificialsovereignty.diplomacy.ForeignAffairs;
import com.swishhyy.artificialsovereignty.diplomacy.ForeignOrders;
import com.swishhyy.artificialsovereignty.diplomacy.KnownKingdoms;
import com.swishhyy.artificialsovereignty.diplomacy.TreatyTerms;
import com.swishhyy.artificialsovereignty.diplomacy.TreatyWatch;
import com.swishhyy.artificialsovereignty.diplomacy.TributeLedger;
import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.governance.TreatyBook;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.navigation.FeatureKind;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.players.Agreements;
import com.swishhyy.artificialsovereignty.players.ChatRequest;
import com.swishhyy.artificialsovereignty.players.CitizenSpeech;
import com.swishhyy.artificialsovereignty.players.Contract;
import com.swishhyy.artificialsovereignty.players.ContractKind;
import com.swishhyy.artificialsovereignty.players.ContractOrders;
import com.swishhyy.artificialsovereignty.players.ContractProgress;
import com.swishhyy.artificialsovereignty.players.Petition;
import com.swishhyy.artificialsovereignty.players.Petitions;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.players.PlayerView;
import com.swishhyy.artificialsovereignty.players.PlayersOrders;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PlayersDiplomacyWave3Test {
    private static final String PLAYER = "11111111-2222-3333-4444-555555555555";
    private static final String OTHER = "99999999-2222-3333-4444-555555555555";

    private static Contract contract(String json) {
        return ContractOrders.parse(JsonParser.parseString("{\"post\":[" + json + "]}")).post().getFirst();
    }

    @Test void contractKindsValidateTargetsAndCountWork() {
        Contract bounty = contract("{\"id\":\"wolves\",\"description\":\"cull\",\"kind\":\"bounty\",\"target\":\"zombie\",\"amount\":3,\"reward\":{\"bread\":4}}");
        assertEquals("minecraft:zombie", bounty.target());
        assertEquals(3, bounty.required());
        Contract shift = contract("{\"id\":\"guard\",\"description\":\"wage\",\"kind\":\"serve\",\"target\":\"claim\",\"amount\":2,\"reward\":{\"emerald\":1}}");
        assertEquals(2 * 60 / ContractKind.PRESENCE_STEP_SECONDS, shift.required());
        assertTrue(shift.type().repeatable());
        Contract explore = contract("{\"id\":\"far\",\"description\":\"map\",\"kind\":\"explore\",\"target\":\"100,-200\",\"reward\":{\"bread\":1}}");
        assertFalse(explore.type().repeatable());
        for (String bad : List.of(
            "{\"id\":\"a\",\"description\":\"d\",\"kind\":\"serve\",\"target\":\"claim\",\"reward\":{\"bread\":1}}",
            "{\"id\":\"a\",\"description\":\"d\",\"kind\":\"explore\",\"target\":\"claim\",\"reward\":{\"bread\":1}}",
            "{\"id\":\"a\",\"description\":\"d\",\"kind\":\"bounty\",\"target\":\"zombie\",\"deliver\":{\"wheat\":1},\"reward\":{\"bread\":1}}",
            "{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"wheat\":1},\"target\":\"claim\",\"reward\":{\"bread\":1}}",
            "{\"id\":\"a\",\"description\":\"d\",\"kind\":\"escort\",\"target\":\"not-a-uuid\",\"amount\":1,\"reward\":{\"bread\":1}}",
            "{\"id\":\"a\",\"description\":\"d\",\"kind\":\"plunder\",\"target\":\"x\",\"reward\":{\"bread\":1}}"))
            assertThrows(IllegalArgumentException.class, () -> contract(bad), bad);
    }

    @Test void contractProgressIsBoundedAndRepeatableOnlyWhereAllowed() {
        ContractProgress progress = new ContractProgress();
        progress.engage("guard", PLAYER);
        assertThrows(IllegalArgumentException.class, () -> progress.engage("guard", PLAYER));
        progress.add("guard", PLAYER, 50, 24);
        assertEquals(24, progress.of("guard", PLAYER), "progress is capped at what the contract needs");
        progress.completed("guard", PLAYER, true);
        assertEquals(0, progress.of("guard", PLAYER), "repeatable work starts over");
        progress.engage("map", PLAYER);
        progress.completed("map", PLAYER, false);
        assertThrows(IllegalArgumentException.class, () -> progress.engage("map", PLAYER), "explore cannot be repeated");
        progress.add("other", OTHER, 1, 1);
        assertEquals(0, progress.of("other", OTHER), "unaccepted work earns nothing");
        for (int i = 0; i < ContractProgress.MAX_CONTRACTS_PER_PLAYER - 1; i++) progress.engage("c" + i, PLAYER);
        assertThrows(IllegalArgumentException.class, () -> progress.engage("one_more", PLAYER));
    }

    @Test void chatRequestsParseOnlyKnownVerbs() {
        assertNull(ChatRequest.parse("hello, my liege"), "free speech is not a request");
        ChatRequest trade = ChatRequest.parse("propose 16 wheat 2 carrot for 1 emerald");
        assertEquals(Map.of("minecraft:wheat", 16, "minecraft:carrot", 2), trade.gives());
        assertEquals(Map.of("minecraft:emerald", 1), trade.wants());
        assertEquals(Petition.Kind.OFFICE, ChatRequest.parse("apply office Royal Builder").kind());
        assertEquals("Royal Builder", ChatRequest.parse("apply office Royal Builder").argument());
        ChatRequest peace = ChatRequest.parse("petition peace we mean no harm");
        assertEquals(Petition.Kind.PEACE, peace.kind());
        assertEquals("we mean no harm", peace.text());
        assertEquals("p3", ChatRequest.parse("settle P3").argument());
        for (String bad : List.of("propose wheat for emerald", "propose 1 wheat for 1 wheat", "petition trade", "apply for knighthood"))
            assertThrows(IllegalArgumentException.class, () -> ChatRequest.parse(bad), bad);
        for (String speech : List.of("accept my apology", "settle", "claim ../x", "history now"))
            assertNull(ChatRequest.parse(speech), "ordinary speech goes to the King: " + speech);
    }

    @Test void petitionsFlowThroughAnswerCounterSettlementAndExpiry() {
        Petitions book = new Petitions();
        Petition trade = book.file(PLAYER, "Alex", Petition.Kind.TRADE, null, Map.of("minecraft:wheat", 16), Map.of("minecraft:emerald", 1), null, 1);
        assertThrows(IllegalArgumentException.class, () -> book.settleable(trade.id, PLAYER), "pending trades cannot be settled");
        book.answer(trade.id, "counter", "make it 32", Map.of("minecraft:wheat", 32), Map.of("minecraft:emerald", 1), 2);
        assertEquals(Petition.Status.COUNTERED, book.get(trade.id).status);
        assertEquals(Map.of("minecraft:wheat", 32), book.settleable(trade.id, PLAYER).fromPlayer);
        assertThrows(IllegalArgumentException.class, () -> book.settleable(trade.id, OTHER), "only the petitioner settles");
        Petition citizenship = book.file(PLAYER, "Alex", Petition.Kind.CITIZENSHIP, null, Map.of(), Map.of(), "please", 2);
        assertThrows(IllegalArgumentException.class, () -> book.file(PLAYER, "Alex", Petition.Kind.CITIZENSHIP, null, Map.of(), Map.of(), null, 2));
        assertThrows(IllegalArgumentException.class, () -> book.answer(citizenship.id, "counter", null, Map.of("minecraft:wheat", 1), Map.of("minecraft:bread", 1), 3));
        book.answer(citizenship.id, "accept", null, null, null, 3);
        assertEquals(Petition.Status.SETTLED, book.get(citizenship.id).status);
        assertEquals(List.of(trade), book.expire(2 + Petitions.SETTLE_DAYS + 1), "an accepted trade must be settled in time");
    }

    @Test void agreementsSupersedeBreakAndEnd() {
        Agreements agreements = new Agreements();
        var peace = agreements.activate(PLAYER, "Alex", Petition.Kind.PEACE, 1);
        var alliance = agreements.activate(PLAYER, "Alex", Petition.Kind.ALLIANCE, 2);
        assertEquals(Agreements.Status.ENDED, peace.status);
        assertEquals("superseded", peace.endedBy);
        assertEquals("allied", alliance.kind.stance());
        Agreements copy = agreements.copy();
        assertSame(Agreements.Status.BROKEN, agreements.breakBy(PLAYER, "player", 3).status);
        assertEquals(Agreements.Status.ACTIVE, copy.active(PLAYER).status, "copies are independent");
        assertNull(agreements.breakBy(PLAYER, "player", 4), "nothing left to break");
        assertThrows(IllegalArgumentException.class, () -> agreements.activate(PLAYER, "Alex", Petition.Kind.TRADE, 5));
    }

    @Test void playersFieldValidatesEveryOrder() {
        assertNotNull(DecisionFields.get("players"));
        var orders = PlayersOrders.parse(JsonParser.parseString("{\"answer\":{\"p1\":{\"decision\":\"counter\",\"playerGives\":{\"wheat\":8},"
            + "\"kingGives\":{\"emerald\":1}}},\"offer\":[{\"player\":\"Alex\",\"kind\":\"alliance\"}],\"end\":[\"a2\"],"
            + "\"appoint\":{\"Alex\":\"Herald\"},\"announce\":\"Market day\",\"warn\":{\"Steve\":\"Leave the farms alone\"}}"));
        assertEquals(List.of("minecraft:wheat", "minecraft:emerald"), orders.itemIds());
        for (String bad : List.of("{\"answer\":{\"p1\":{\"decision\":\"maybe\"}}}", "{\"answer\":{\"x\":{\"decision\":\"accept\"}}}",
            "{\"answer\":{\"p1\":{\"decision\":\"accept\",\"kingGives\":{\"bread\":1}}}}", "{\"offer\":[{\"player\":\"Alex\",\"kind\":\"trade\"}]}",
            "{\"appoint\":{\"a b\":\"x\"}}", "{\"crown\":\"Alex\"}"))
            assertThrows(IllegalArgumentException.class, () -> PlayersOrders.parse(JsonParser.parseString(bad)), bad);
    }

    @Test void foreignFieldAndTypedTermsAreStrict() {
        assertNotNull(DecisionFields.get("foreign"));
        assertTrue(PrimitiveCatalog.contains("scout") && !PrimitiveCatalog.contains("reconnoiter") && PrimitiveCatalog.contains("pay_tribute"));
        var orders = ForeignOrders.parse(JsonParser.parseString("{\"terms\":{\"t1\":{\"type\":\"tribute\"}},\"sanction\":[\"king:b\",\"player:Steve\"],"
            + "\"ambassadors\":{\"b\":\"" + PLAYER + "\"}}"));
        assertEquals(List.of("king:b", "player:Steve"), orders.sanction());
        assertThrows(IllegalArgumentException.class, () -> ForeignOrders.parse(JsonParser.parseString("{\"sanction\":[\"king:b\"],\"lift\":[\"king:b\"]}")));
        assertThrows(IllegalArgumentException.class, () -> ForeignOrders.parse(JsonParser.parseString("{\"ambassadors\":{\"b\":\"the King\"}}")));
        TreatyTerms tribute = terms("{\"type\":\"tribute\",\"payer\":\"b\",\"items\":{\"bread\":8},\"everyDays\":3,\"endsIf\":[\"tribute_missed\"]}");
        assertEquals(List.of(new TreatyTerms.Obligation("b", "a", Map.of("minecraft:bread", 8))), tribute.obligations("a", "b"));
        assertTrue(terms("{\"type\":\"alliance\"}").mutualDefense());
        for (String bad : List.of("{\"type\":\"tribute\",\"payer\":\"c\",\"items\":{\"bread\":1},\"everyDays\":1}",
            "{\"type\":\"peace\",\"items\":{\"bread\":1}}", "{\"type\":\"ultimatum\",\"deadlineDay\":10}",
            "{\"type\":\"ultimatum\",\"deadlineDay\":" + (10 + TreatyBook.PROPOSAL_DAYS + 1) + "}", "{\"type\":\"territory\",\"maxRadius\":{\"c\":16}}",
            "{\"type\":\"peace\",\"endsIf\":[\"rain\"]}", "{\"type\":\"conquest\"}"))
            assertThrows(IllegalArgumentException.class, () -> terms(bad), bad);
    }

    private static TreatyTerms terms(String json) {
        return TreatyTerms.parse(JsonParser.parseString(json), "foreign.terms.t1", "a", "b", 10, TreatyBook.PROPOSAL_DAYS);
    }

    @Test void tributeLedgerCountsEachMissedPeriodOnce() {
        TributeLedger ledger = new TributeLedger();
        assertEquals(0, TributeLedger.period(10, 12, 3));
        assertEquals(1, TributeLedger.period(10, 13, 3));
        ledger.pay(0);
        assertThrows(IllegalArgumentException.class, () -> ledger.pay(0));
        assertEquals(0, ledger.settle(1), "period 0 was paid");
        assertEquals(2, ledger.settle(3), "periods 1 and 2 ended unpaid");
        assertEquals(0, ledger.settle(3), "already counted");
        assertEquals("paid 1, missed 2", ledger.toString());
    }

    /** Proposer "a" and partner "b" with an active treaty "a:t1" carrying the given terms. */
    private record Pact(TreatyBook book, ForeignAffairs affairs, Treaty treaty) {}

    private static Pact pact(String json, boolean accept) {
        TreatyBook book = new TreatyBook();
        Treaty treaty = Treaty.propose("t1", "a", "b", "words", null, 10);
        book.add(treaty);
        if (accept) treaty.accept("b", 10);
        ForeignAffairs affairs = new ForeignAffairs();
        affairs.terms.put(treaty.key(), terms(json));
        return new Pact(book, affairs, treaty);
    }

    @Test void treatyWatchFindsMissedTributeWarsTerritoryAndUltimatums() {
        Pact tribute = pact("{\"type\":\"tribute\",\"payer\":\"b\",\"items\":{\"bread\":8},\"everyDays\":2,\"endsIf\":[\"tribute_missed\"]}", true);
        var findings = TreatyWatch.daily("a", tribute.book(), tribute.affairs(), 14, king -> 32, (x, y) -> false);
        assertEquals(1, findings.size());
        assertEquals(TreatyWatch.Event.TRIBUTE_MISSED, findings.getFirst().event());
        assertEquals("b", findings.getFirst().culprit());
        assertTrue(findings.getFirst().ends());
        assertTrue(TreatyWatch.daily("b", tribute.book(), tribute.affairs(), 14, king -> 32, (x, y) -> false).isEmpty(),
            "only the proposer's records run the check");

        Pact peace = pact("{\"type\":\"non_aggression\"}", true);
        var war = TreatyWatch.daily("a", peace.book(), peace.affairs(), 11, king -> 32, (x, y) -> x.equals("b"));
        assertEquals(TreatyWatch.Event.VIOLATION, war.getFirst().event());
        assertEquals("b", war.getFirst().culprit());
        assertFalse(war.getFirst().ends());
        assertTrue(TreatyWatch.daily("a", peace.book(), peace.affairs(), 12, king -> 32, (x, y) -> x.equals("b")).isEmpty(), "reported once");
        assertNotNull(TreatyWatch.attack(peace.treaty(), terms("{\"type\":\"non_aggression\"}"), peace.affairs(), "a", 12, "here"));
        assertNull(TreatyWatch.attack(peace.treaty(), terms("{\"type\":\"non_aggression\"}"), peace.affairs(), "a", 12, "here"), "once a day");

        Pact border = pact("{\"type\":\"territory\",\"maxRadius\":{\"a\":24},\"endsIf\":[\"violation\"]}", true);
        var claim = TreatyWatch.daily("a", border.book(), border.affairs(), 11, king -> king.equals("a") ? 40 : 16, (x, y) -> false);
        assertEquals("a", claim.getFirst().culprit());
        assertTrue(claim.getFirst().ends());

        Pact ultimatum = pact("{\"type\":\"ultimatum\",\"deadlineDay\":13,\"onExpiry\":\"war\"}", false);
        assertTrue(TreatyWatch.daily("a", ultimatum.book(), ultimatum.affairs(), 12, king -> 32, (x, y) -> false).isEmpty());
        var due = TreatyWatch.daily("a", ultimatum.book(), ultimatum.affairs(), 13, king -> 32, (x, y) -> false);
        assertEquals(TreatyWatch.Event.ULTIMATUM, due.getFirst().event());
        assertTrue(due.getFirst().war());

        Pact pending = pact("{\"type\":\"non_aggression\"}", false);
        assertTrue(TreatyWatch.daily("a", pending.book(), pending.affairs(), 11, king -> 32, (x, y) -> true).isEmpty(),
            "a proposal binds nobody");
        pending.treaty().reject("b", 11);
        TreatyWatch.daily("a", pending.book(), pending.affairs(), 12, king -> 32, (x, y) -> true);
        assertTrue(pending.affairs().terms.isEmpty(), "terms of an ended treaty are dropped");
    }

    @Test void kingsOnlyKnowKingdomsTheyMetHeardOfOrSaw() {
        KingdomState self = new KingdomState(), stranger = new KingdomState(), neighbour = new KingdomState(), pen = new KingdomState();
        stranger.offers = Map.of();
        Map<String, KingdomState> all = Map.of("a", self, "b", stranger, "c", neighbour, "d", pen);
        assertEquals("[]", KnownKingdoms.others("a", self, all));
        GeographyMemory.of(self).observe(FeatureKind.CLAIM, "c", 300, 64, -40, "minecraft:overworld", 2);
        self.relations().foreign().contact("d", 3);
        assertTrue(KnownKingdoms.knows("a", self, "c"));
        assertFalse(KnownKingdoms.knows("a", self, "b"));
        String others = KnownKingdoms.others("a", self, all);
        assertTrue(others.contains("c claim seen at 300,-40") && others.contains("d (location unknown)") && !others.contains("b"), others);
        assertFalse(KnownKingdoms.offers("a", self, all).contains("b="));
    }

    @Test void decreesNameKingdomsByWholeId() {
        var ids = List.of("king_1", "king_2", "king_3", "king_10");
        assertEquals(List.of("king_3"), KnownKingdoms.namedIn("king_2", "You are king_2. Conquer king_3's realm.", ids));
        assertEquals(List.of("king_10"), KnownKingdoms.namedIn("king_2", "Raid king_10.", ids));
        assertEquals(List.of(), KnownKingdoms.namedIn("king_2", "Grow more wheat.", ids));
    }

    @Test void playerViewShowsOnlyTheViewersOwnRecords() {
        KingdomState state = new KingdomState();
        state.government.name = "Northmark";
        state.government.taxBread = 2;
        state.members.put("Alex", "member");
        var players = state.relations().players();
        players.conversations.warn(PLAYER, "Alex", 3, "stay off the wheat");
        players.conversations.warn(OTHER, "Steve", 3, "secret warning for Steve");
        players.appointments.put("Alex", "Herald");
        state.relations().foreign().sanctions.add("player:Steve");
        PlayerView view = PlayerView.build("king_1", state, new PlayerView.Viewer("Alex", PLAYER, 3));
        String text = view.toText();
        assertTrue(text.contains("stay off the wheat") && text.contains("Office: Herald") && text.contains("Membership: member"), text);
        assertFalse(text.contains("Steve"), "another player's records stay private");
        assertTrue(PlayerView.build("king_1", state, new PlayerView.Viewer("Steve", OTHER, 3)).toText().contains("sanctions you"));
        PlayerView parsed = PlayerView.fromJson(view.toJson());
        assertEquals(view.sections().size(), parsed.sections().size());
        players.conversations.add(PLAYER, "Alex", 3, "you", "x".repeat(400));
        assertTrue(view.toJson().length() <= PlayerView.MAX_JSON);
    }

    @Test void citizensAnswerDeterministicallyAndOfficersReportTheirDepartment() {
        KingdomState state = new KingdomState();
        CitizenState officer = new CitizenState();
        officer.uuid = OTHER;
        officer.title = "Steward";
        Department farms = new Department();
        farms.members = List.of(OTHER, PLAYER);
        farms.officers = List.of(OTHER);
        farms.lastReport = "harvest is in";
        state.management().departments.put("farms", farms);
        state.government.laws.put("no_theft", "Do not steal");
        String said = CitizenSpeech.citizen("king_1", state, officer, "Alex", PLAYER);
        assertEquals(said, CitizenSpeech.citizen("king_1", state, officer, "Alex", PLAYER));
        assertTrue(said.contains("I lead the farms department: 2 members") && said.contains("harvest is in"), said);
        String king = CitizenSpeech.king("king_1", state, "Alex", PLAYER);
        assertTrue(king.contains("@king_1") && king.contains("no theft") && !king.contains("no_theft"), king);
    }

    @Test void newRecordsSurviveSaveAndOldSavesLoadWithoutThem(@TempDir Path directory) throws Exception {
        KingdomState kingdom = new KingdomState();
        assertNull(kingdom.relations, "old saves have no relations");
        kingdom.relations().players().petitions.file(PLAYER, "Alex", Petition.Kind.PEACE, null, Map.of(), Map.of(), "hi", 1);
        kingdom.relations().players().agreements.activate(PLAYER, "Alex", Petition.Kind.ALLIANCE, 1);
        kingdom.relations().players().contracts.engage("guard", PLAYER);
        kingdom.relations().foreign().terms.put("a:t1", terms("{\"type\":\"tribute\",\"payer\":\"b\",\"items\":{\"bread\":8},\"everyDays\":3}"));
        kingdom.relations().foreign().ledger("a:t1", "b").pay(0);
        Path file = directory.resolve("state.json");
        WorldStateStore.save(file, Map.of("a", kingdom), 0);
        KingdomState loaded = WorldStateStore.load(file, 1).kingdoms().get("a");
        assertEquals(Petition.Kind.PEACE, loaded.relations().players().petitions.open().getFirst().kind);
        assertEquals("allied", loaded.relations().players().agreements.active(PLAYER).kind.stance());
        assertTrue(loaded.relations().players().contracts.engaged("guard", PLAYER));
        assertEquals(8, loaded.relations().foreign().terms.get("a:t1").items().get("minecraft:bread"));
        assertFalse(loaded.relations().foreign().ledger("a:t1", "b").payable(0));
    }

    @Test void interactionSwitchesDefaultOnAndValidate() {
        PlayerSettings defaults = PlayerSettings.defaults();
        assertTrue(defaults.allowKingChat() && defaults.allowCitizenDialogue() && defaults.allowPetitions()
            && defaults.allowAgreements() && defaults.allowCitizenInventoryEdit());
        assertFalse(new PlayerSettings(null, null, null, null, null, null, null, null, null, false).allowCitizenInventoryEdit());
        assertEquals(PlayerSettings.DEFAULT_KING_CHAT_COOLDOWN_SECONDS, defaults.kingChatCooldownSeconds());
        assertThrows(IllegalArgumentException.class, () -> new PlayerSettings(null, null, null, null, null,
            PlayerSettings.MAX_CHAT_COOLDOWN_SECONDS + 1, null, null, null).validate());
    }
}
