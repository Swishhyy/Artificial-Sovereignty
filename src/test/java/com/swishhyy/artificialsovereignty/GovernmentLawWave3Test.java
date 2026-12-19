package com.swishhyy.artificialsovereignty;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.governance.Appointments;
import com.swishhyy.artificialsovereignty.governance.Bounties;
import com.swishhyy.artificialsovereignty.governance.Citizenship;
import com.swishhyy.artificialsovereignty.governance.CivicOrders;
import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.GovernmentPlan;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.Politics;
import com.swishhyy.artificialsovereignty.governance.Polity;
import com.swishhyy.artificialsovereignty.governance.TaxRoll;
import com.swishhyy.artificialsovereignty.governance.TrialDocket;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.governance.Usurpation;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class GovernmentLawWave3Test {
    private static final String ALICE = "00000000-0000-0000-0000-00000000000a";
    private static final String BOB = "00000000-0000-0000-0000-00000000000b";
    private static final Gson GSON = new Gson();

    private static Government withLaw(String json) {
        var government = new Government();
        government.setLaw("rule", "No trespassing", 0);
        government.offices.put("marshal", "keeps order");
        var rule = GSON.fromJson(json, Government.Enforcement.class);
        government.setEnforcement("rule", rule);
        return government;
    }

    @Test void warningsPrecedePenaltiesAndRepeatOffensesEscalate() {
        var rule = withLaw("""
            {"event":"block_break","response":"fine","fineBread":3,"warnings":2,"repeatAfter":4,"repeatResponse":"exile",
             "exileDays":5,"also":["report"]}""").enforcement.get("rule");
        assertEquals(List.of("warn"), rule.responsesFor(0));
        assertEquals(List.of("warn"), rule.responsesFor(1));
        assertEquals(List.of("fine", "report"), rule.responsesFor(2));
        assertEquals(List.of("fine", "report", "exile"), rule.responsesFor(3));
    }

    @Test void exceptionsCoverMembershipStanceAndOffice() {
        var rule = withLaw("""
            {"event":"entry","response":"warn","exceptions":["allies","officeholders"],"membersExempt":true}""").enforcement.get("rule");
        assertTrue(rule.exempts("member", "neutral", false));
        assertTrue(rule.exempts(null, "allied", false));
        assertTrue(rule.exempts(null, "neutral", true));
        assertFalse(rule.exempts("invited", "peaceful", false));
    }

    @Test void structuredRulesRejectIncompleteParameters() {
        assertThrows(IllegalArgumentException.class, () -> withLaw("{\"event\":\"carrying\",\"response\":\"warn\"}"));
        assertThrows(IllegalArgumentException.class, () -> withLaw("{\"event\":\"zone_entry\",\"response\":\"warn\"}"));
        assertThrows(IllegalArgumentException.class, () -> withLaw("{\"event\":\"entry\",\"response\":\"warn\",\"authority\":\"nobody\"}"));
        assertThrows(IllegalArgumentException.class, () -> withLaw("{\"event\":\"entry\",\"response\":\"restitution\"}"));
        assertThrows(IllegalArgumentException.class, () -> withLaw("{\"event\":\"entry\",\"response\":\"warn\",\"repeatAfter\":3}"));
        assertDoesNotThrow(() -> withLaw("""
            {"event":"zone_entry","response":"detain","detainDays":2,"zone":"vault","authority":"marshal"}"""));
    }

    @Test void lawRevisionsAreRecordedAndExpiredLawsAreRepealed() {
        var government = new Government();
        government.setLaw("curfew", "Indoors at night", 1);
        government.setLaw("curfew", "Indoors at night", 2);
        government.setLaw("curfew", "Indoors after dusk", 3);
        var record = government.lawRecords.get("curfew");
        assertEquals(2, record.revision);
        assertEquals(1, record.enactedDay);
        assertEquals(1, record.history.size());
        record.expiresDay = 5;
        assertEquals(List.of(), government.expireLaws(4));
        assertEquals(List.of("curfew"), government.expireLaws(5));
        assertFalse(government.laws.containsKey("curfew"));
        assertEquals(5, government.lawRecords.get("curfew").repealedDay);
        government.setLaw("ghost", "", 6);
        assertFalse(government.lawRecords.containsKey("ghost"));
    }

    @Test void polityIsValidatedOnADetachedCopy() {
        var current = new Government();
        current.setLaw("tax", "Members pay", 0);
        var decision = KingDecision.parse("""
            {"government":{"offices":{"marshal":"order","envoy":"talks"},"polity":{"form":"council monarchy","religion":"the sun",
             "citizenRights":["shelter"],"membershipRules":{"maxOffenses":2,"refuseWanted":true,"feeItem":"emerald","feeCount":3},
             "taxItem":"wheat","ownership":{"granary":"department:farms"},"authority":{"marshal":["arrest","command"],"envoy":["diplomacy"]},
             "curfew":{"fromHour":22,"toHour":5},"lawExpiry":{"tax":10}}}}""");
        var changed = GovernmentPlan.preview(current, decision, 64, 3);
        Polity polity = changed.polity();
        assertEquals("council monarchy", polity.form);
        assertEquals("minecraft:wheat", polity.taxItemId());
        assertEquals("minecraft:emerald", polity.membershipRules.feeItem());
        assertTrue(polity.holdsPower("marshal", "arrest"));
        assertTrue(polity.anyoneHolds("diplomacy"));
        assertEquals("department:farms", polity.owner("granary"));
        assertEquals("crown", polity.owner("unlisted"));
        assertEquals(13, changed.lawRecords.get("tax").expiresDay);
        assertEquals("", current.polity().form);
        var badPower = KingDecision.parse("{\"government\":{\"polity\":{\"authority\":{\"ghost\":[\"arrest\"]}}}}");
        assertThrows(IllegalArgumentException.class, () -> GovernmentPlan.preview(current, badPower, 64, 3));
        var unknown = KingDecision.parse("{\"government\":{\"polity\":{\"tyranny\":true}}}");
        assertThrows(IllegalArgumentException.class, () -> GovernmentPlan.preview(current, unknown, 64, 3));
    }

    @Test void curfewWindowsWrapPastMidnight() {
        var night = new Polity.Curfew(22, 5);
        assertTrue(night.active(18000));   // midnight
        assertTrue(night.active(16000));   // 22:00
        assertFalse(night.active(0));      // 06:00
        assertFalse(night.active(6000));   // noon
        var midday = new Polity.Curfew(11, 14);
        assertTrue(midday.active(6000));
        assertFalse(midday.active(9000));  // 15:00
    }

    @Test void civicOrdersParseAndRejectSentencesForTheInnocent() {
        var orders = CivicOrders.parse(JsonParser.parseString("""
            {"verdicts":{"player:%s":{"verdict":"guilty","detainDays":2,"restitutionItem":"oak_log","restitutionCount":4}},
             "bounties":{"Alice":{"item":"emerald","count":3,"days":7},"Bob":null},
             "appointments":{"marshal":"citizen:%s","envoy":""},"factions":{"farmers":{"leader":"x","members":["x"],"aim":"bread"},"old":null},
             "prison":{"x":1,"y":64,"z":2,"radius":3},"applications":{"Carol":"accept"}}""".formatted(ALICE, BOB)));
        assertTrue(orders.verdicts().get("player:" + ALICE).guilty());
        assertEquals("minecraft:emerald", orders.bounties().get("Alice").item());
        assertNull(orders.bounties().get("Bob"));
        assertEquals(Set.of("old"), orders.dissolved());
        assertEquals(3, orders.prison().radius());
        assertTrue(orders.applications().get("Carol"));
        assertThrows(IllegalArgumentException.class, () -> CivicOrders.parse(JsonParser.parseString(
            "{\"verdicts\":{\"Alice\":{\"verdict\":\"innocent\",\"fineBread\":2}}}")));
        assertThrows(IllegalArgumentException.class, () -> CivicOrders.parse(JsonParser.parseString(
            "{\"prison\":{\"x\":0,\"y\":64,\"z\":0,\"radius\":40}}")));
        assertThrows(IllegalArgumentException.class, () -> CivicOrders.parse(JsonParser.parseString("{\"coup\":{}}")));
    }

    @Test void sentencesExpireAndPardonsLiftEverything() {
        var justice = new Justice();
        justice.record(ALICE, "Alice", new Justice.Offense(1, "rule", "entry", 1, "fine"));
        justice.demandFine(ALICE, 5, 1);
        justice.demandRestitution(ALICE, "minecraft:oak_log", 4);
        justice.exile(ALICE, 6);
        justice.arrest(ALICE);
        assertTrue(justice.arrested(ALICE));
        justice.detain(ALICE, 3);
        assertFalse(justice.arrested(ALICE));
        assertTrue(justice.detained(ALICE, 3));
        assertEquals(List.of(), justice.expire(3, 10));
        assertEquals(List.of("Alice"), justice.expire(4, 10));
        assertFalse(justice.detained(ALICE, 4));
        assertEquals(5, justice.fineOwed(ALICE));
        justice.expire(11, 10);
        assertEquals(0, justice.fineOwed(ALICE));
        assertTrue(justice.exiled(ALICE, 6));
        justice.pardon(ALICE);
        assertFalse(justice.exiled(ALICE, 6));
        assertTrue(justice.restitutionOwed(ALICE).isEmpty());
        justice.detainCitizen(BOB, 2);
        assertTrue(justice.citizenDetained(BOB, 2));
        assertEquals(List.of(BOB), justice.expireCitizenDetentions(3));
    }

    @Test void bountiesAreEarnedOnceAndOpenOnesLapse() {
        var bounties = new Bounties();
        bounties.post(ALICE, "Alice", "minecraft:emerald", 3, 1, 2);
        assertNull(bounties.earn(ALICE, ALICE, "Alice", 1));
        assertNotNull(bounties.earn(ALICE, BOB, "Bob", 2));
        assertNull(bounties.earn(ALICE, BOB, "Bob", 2));
        assertEquals(List.of(ALICE), bounties.earnedBy(BOB));
        assertEquals(List.of(), bounties.expire(10));
        bounties.settle(ALICE);
        bounties.post(BOB, "Bob", "minecraft:emerald", 1, 1, 1);
        assertEquals(List.of("Bob"), bounties.expire(3));
        assertThrows(IllegalArgumentException.class, () -> bounties.post(ALICE, "Alice", "minecraft:emerald", 65, 1, 1));
    }

    @Test void taxArrearsAccrueForMembersWhoDidNotPay() {
        var roll = new TaxRoll();
        Map<String, String> members = new HashMap<>(Map.of("Alice", "member", "Bob", "member", "Carol", "invited"));
        Map<String, Long> paid = new HashMap<>();
        // A new member's first full day is not assessed.
        assertEquals(List.of(), roll.assess(1, members, paid, true));
        assertEquals(List.of(), roll.assess(2, members, paid, true));
        paid.put("Bob", 2L);
        assertEquals(List.of("Alice"), roll.assess(3, members, paid, true));
        assertEquals(List.of(), roll.assess(3, members, paid, true));
        roll.assess(4, members, paid, true);
        assertEquals(2, roll.arrears("Alice"));
        assertEquals(1, roll.arrears("Bob"));
        roll.rename("Alice", "Alicia");
        assertEquals(2, roll.arrears("Alicia"));
        members.remove("Bob");
        roll.assess(5, members, paid, false);
        assertEquals(0, roll.arrears("Bob"));
    }

    @Test void membershipFollowsARenamedPlayer() {
        var citizenship = new Citizenship();
        Map<String, String> members = new HashMap<>(Map.of("Alice", "member"));
        citizenship.bind(ALICE, "Alice");
        assertEquals("Alice", citizenship.followRename(members, ALICE, "Alicia"));
        assertEquals("member", members.get("Alicia"));
        assertNull(citizenship.followRename(members, ALICE, "Alicia"));
        assertTrue(citizenship.apply(BOB, "Bob", 1));
        assertEquals(BOB, citizenship.applicant("bob"));
        members.put("Bob", "denied");
        citizenship.retainUndecided(members);
        assertNull(citizenship.application(BOB));
    }

    @Test void playersHoldOfficesOnlyAfterAccepting() {
        var appointments = new Appointments();
        appointments.offer("marshal", new Appointments.Holder("player:" + ALICE, "Alice", 1));
        assertNull(appointments.holder("marshal"));
        assertNull(appointments.accept("marshal", BOB, "Bob"));
        assertEquals("Alicia", appointments.accept("marshal", ALICE, "Alicia").name());
        assertEquals(List.of("marshal"), appointments.officesOf(ALICE));
        appointments.appoint("steward", new Appointments.Holder("citizen:" + BOB, BOB, 2));
        assertEquals(List.of(BOB), appointments.citizenHolders());
        appointments.retain(Set.of("steward"));
        assertNull(appointments.holder("marshal"));
    }

    @Test void hungerDrivesRebellionAndAMajorityRebellionYieldsChallengers() {
        var politics = new Politics();
        var starving = List.of(new Politics.Condition(ALICE, 2, true, false, false), new Politics.Condition(BOB, 2, true, false, false));
        politics.setFaction("hungry", new Politics.Faction(BOB, List.of(ALICE, BOB), "bread"), Set.of(ALICE, BOB));
        long day = 0;
        while (politics.rebels().isEmpty() && day < 20) politics.advance(++day, starving, 25, 50, true);
        assertEquals(Set.of(ALICE, BOB), Set.copyOf(politics.rebels()));
        assertEquals(List.of(), politics.challengers(List.of(ALICE, BOB), 3));
        politics.advance(++day, starving, 25, 50, true);
        politics.advance(++day, starving, 25, 50, true);
        assertEquals(BOB, politics.challengers(List.of(ALICE, BOB), 3).getFirst());
        var fed = List.of(new Politics.Condition(ALICE, 0, false, false, true), new Politics.Condition(BOB, 0, false, false, true));
        while (!politics.rebels().isEmpty() && day < 200) politics.advance(++day, fed, 25, 50, true);
        assertTrue(politics.rebels().isEmpty());
        assertEquals(List.of(new Politics.Change("rebellion_ended", "Rebellion ended: the server does not allow rebellions.")),
            rebelThenDisallow());
    }

    private static List<Politics.Change> rebelThenDisallow() {
        var politics = new Politics();
        var starving = List.of(new Politics.Condition(ALICE, 3, true, true, false), new Politics.Condition(BOB, 3, true, true, false));
        for (long day = 1; politics.rebels().isEmpty() && day < 20; day++) politics.advance(day, starving, 25, 50, true);
        return politics.advance(100, starving, 25, 50, false);
    }

    @Test void aChallengerTakesTheThroneAndTheKingBecomesACitizen() {
        var kingdom = new KingdomState();
        kingdom.kingUuid = ALICE;
        kingdom.kingBehavior = new CitizenState();
        var challenger = new CitizenState();
        challenger.uuid = BOB;
        kingdom.workers.add(challenger);
        kingdom.memory = "old plans";
        int generation = kingdom.generation;
        var deposed = Usurpation.crown(kingdom, BOB);
        assertEquals(BOB, kingdom.kingUuid);
        assertSame(challenger, kingdom.kingBehavior);
        assertEquals(ALICE, deposed.uuid);
        assertEquals(List.of(deposed), kingdom.workers);
        assertEquals(generation + 1, kingdom.generation);
        assertEquals("", kingdom.memory);
        assertThrows(IllegalStateException.class, () -> Usurpation.crown(kingdom, BOB));
    }

    @Test void trialDocketKeepsOneCasePerSubject() {
        var docket = new TrialDocket();
        docket.open(ALICE, "Alice", 1, "theft");
        docket.open(ALICE, "Alice", 2, "again");
        assertTrue(docket.pending(ALICE));
        assertEquals(1, docket.close(ALICE).openedDay());
        assertFalse(docket.pending(ALICE));
    }

    @Test void governanceSettingsDefaultSafelyAndRejectUnknownNames() {
        var defaults = GSON.fromJson("{\"allowForcedFines\":true}", GovernanceSettings.class);
        defaults.validate();
        assertEquals("record", defaults.playerDetention());
        assertFalse(defaults.allowArrests() || defaults.allowBounties() || defaults.allowRebellion() || defaults.allowLeadershipChallenge());
        assertTrue(defaults.eventEnabled("sprint"));
        var disabled = GSON.fromJson("{\"disabledEvents\":[\"sprint\"],\"disabledResponses\":[\"exile\"]}", GovernanceSettings.class);
        assertFalse(disabled.eventEnabled("sprint"));
        assertFalse(disabled.responseEnabled("exile"));
        assertThrows(IllegalArgumentException.class, () -> GSON.fromJson("{\"disabledEvents\":[\"flying\"]}", GovernanceSettings.class).validate());
        assertThrows(IllegalArgumentException.class, () -> GSON.fromJson("{\"playerDetention\":\"jail\"}", GovernanceSettings.class).validate());
    }

    @Test void olderEnforcementEntriesStillLoad() {
        var legacy = GSON.fromJson("{\"event\":\"armed\",\"response\":\"warn\",\"membersExempt\":true}", Government.Enforcement.class);
        assertEquals(List.of("warn"), legacy.responsesFor(5));
        assertEquals(List.of("members"), legacy.exemptGroups());
        assertEquals(Government.DEFAULT_ZONE_RADIUS, legacy.effectiveZoneRadius());
        assertEquals("armed -> warn, except [members]", legacy.toString());
        var government = withLaw("{\"event\":\"entry\",\"response\":\"fine\",\"fineBread\":2,\"authority\":\"marshal\"}");
        String view = government.observation();
        assertTrue(view.contains("entry -> fine, fine 2 bread, enforced by marshal"), view);
        assertFalse(view.contains("zoneRadius"), view);
    }
}
