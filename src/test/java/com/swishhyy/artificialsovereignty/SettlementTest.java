package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.settlement.SettleHandler;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.settlement.KingFounding;
import com.swishhyy.artificialsovereignty.world.settlement.RecruitmentCheck;
import com.swishhyy.artificialsovereignty.world.settlement.Separation;
import com.swishhyy.artificialsovereignty.world.settlement.SettleField;
import com.swishhyy.artificialsovereignty.world.settlement.SettlementRecord;
import com.swishhyy.artificialsovereignty.world.settlement.SettlementSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** King spawn separation, scouting bookkeeping, the settle field and recruitment blockers (issues #8, #9, #10). */
class SettlementTest {
    @Test void separationRejectsCloseSitesInTheSameDimensionOnly() {
        var others = List.of(new Separation.Site("king_2", "minecraft:overworld", 0, 0));
        assertNotNull(Separation.problem("minecraft:overworld", 100, 100, others, 256));
        assertTrue(Separation.problem("minecraft:overworld", 100, 100, others, 256).contains("king_2"));
        assertNull(Separation.problem("minecraft:overworld", 256, 0, others, 256), "exactly the minimum is allowed");
        String justShort = Separation.problem("minecraft:overworld", 45, 45, others, 64); // 63.6 blocks away
        assertTrue(justShort.startsWith("63 blocks") && justShort.contains("move 1 more"), justShort);
        var example = java.util.regex.Pattern.compile("for example (-?\\d+),(-?\\d+)").matcher(justShort);
        assertTrue(example.find(), justShort);
        int ex = Integer.parseInt(example.group(1)), ez = Integer.parseInt(example.group(2));
        assertNull(Separation.problem("minecraft:overworld", ex, ez, others, 64), "the suggested site itself keeps the distance");
        assertNull(Separation.problem("minecraft:the_nether", 10, 10, others, 256));
        assertNull(Separation.problem("minecraft:overworld", 10, 10, others, 0), "0 turns separation off");
        // A live run: 64 blocks from king_2's centre but still on its claim square, which founding refuses.
        var claimed = List.of(new Separation.Site("king_2", "minecraft:overworld", 488, 552, 72));
        String onClaim = Separation.problem("minecraft:overworld", 523, 494, claimed, 64);
        assertNotNull(onClaim);
        assertTrue(onClaim.contains("claim of king_2"), onClaim);
        var suggested = java.util.regex.Pattern.compile("for example (-?\\d+),(-?\\d+)").matcher(onClaim);
        assertTrue(suggested.find(), onClaim);
        int cx = Integer.parseInt(suggested.group(1)), cz = Integer.parseInt(suggested.group(2));
        assertNull(Separation.problem("minecraft:overworld", cx, cz, claimed, 64), "the suggested site clears the claim too");
        assertTrue(Math.max(Math.abs(cx - 488), Math.abs(cz - 552)) > 72);
    }

    @Test void otherSitesUseClaimCentersAndScoutingSpawnPoints() {
        KingdomState founded = new KingdomState();
        founded.claimEstablished = true;
        founded.centerX = 50;
        founded.centerZ = 60;
        KingdomState scouting = new KingdomState();
        scouting.settlement = SettlementRecord.scouting("minecraft:overworld", -500, 20, 1000);
        KingdomState collapsed = new KingdomState();
        collapsed.claimEstablished = true;
        collapsed.collapsed = true;
        KingdomState self = new KingdomState();
        self.claimEstablished = true;
        var sites = KingFounding.otherSites("me", Map.of("a", founded, "b", scouting, "c", collapsed, "me", self));
        assertEquals(2, sites.size());
        assertTrue(sites.contains(new Separation.Site("a", "minecraft:overworld", 50, 60, founded.government.radius + 40)),
            "a founded claim carries its reach: radius plus the 40-block margin founding keeps");
        assertTrue(sites.contains(new Separation.Site("b", "minecraft:overworld", -500, 20)));
    }

    @Test void scoutingRecordKeepsDistinctBoundedSurveysAndClearsOnFounding() {
        SettlementRecord record = SettlementRecord.scouting("minecraft:overworld", 0, 0, 24000);
        assertTrue(record.scouting);
        assertFalse(record.expired(23999));
        assertTrue(record.expired(24000));
        assertTrue(record.withinRadius(90, 90, 128));
        assertFalse(record.withinRadius(100, 100, 128));
        record.note(candidate(0, 0, 3));
        record.note(candidate(10, 0, 9));
        assertEquals(1, record.candidates.size(), "a survey near a remembered one replaces it");
        assertEquals(9, record.candidates.getFirst().logs);
        assertFalse(record.unsurveyed(5, 5));
        assertTrue(record.unsurveyed(100, 0));
        for (int i = 1; i <= SettlementRecord.MAX_CANDIDATES + 2; i++) record.note(candidate(i * 100, 0, i));
        assertEquals(SettlementRecord.MAX_CANDIDATES, record.candidates.size());
        assertEquals(300, record.candidates.getFirst().x, "the oldest surveys are dropped first");
        record.order(400, 0);
        String text = record.render(12000, 128);
        assertTrue(text.contains("\"settle\""), text);
        assertTrue(text.contains("10 minutes"), text);
        assertTrue(text.contains("Chosen: 400,0"), text);
        assertTrue(text.contains("[800,0 y64 plains logs=8"), text);
        record.settled();
        assertFalse(record.scouting);
        assertFalse(record.hasOrder());
        assertTrue(record.candidates.isEmpty());
    }

    @Test void foundedAndOldSavesAreNotScouting() {
        KingdomState old = new KingdomState();
        assertFalse(old.scouting(), "saves without a settlement record were founded at spawn");
        old.settlement = SettlementRecord.scouting("minecraft:overworld", 0, 0, 1);
        assertTrue(old.scouting());
        old.settlement.settled();
        assertFalse(old.scouting());
    }

    @Test void settleFieldNeedsExactlyWholeCoordinates() {
        var field = DecisionFields.get(SettleField.NAME);
        assertNotNull(field, "settle must be a registered decision field");
        assertEquals(new SettleField.Site(120, -40), SettleField.site(JsonParser.parseString("{\"x\":120,\"z\":-40}")));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("{\"x\":1}")));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("{\"x\":1,\"z\":2,\"y\":3}")));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("{\"x\":1.5,\"z\":2}")));
        assertThrows(IllegalArgumentException.class, () -> field.validate(JsonParser.parseString("\"here\"")));
        assertTrue(field.reference().contains(String.valueOf(SettlementRecord.SETTLE_REACH)));
    }

    @Test void settlementSettingsDefaultAndValidate(@TempDir Path directory) throws Exception {
        var defaults = SettlementSettings.defaults();
        assertEquals(256, defaults.minKingdomSeparation());
        assertEquals(1, defaults.scoutingDays());
        assertEquals(128, defaults.scoutRadius());
        Files.createDirectories(directory.resolve(SettlementSettings.FILE_NAME).getParent());
        Files.writeString(directory.resolve(SettlementSettings.FILE_NAME), "{\"scoutingDays\":0}");
        var loaded = SettlementSettings.load(directory);
        assertEquals(0, loaded.scoutingDays());
        assertEquals(256, loaded.minKingdomSeparation(), "missing values keep their defaults");
        assertThrows(IllegalArgumentException.class, () -> new SettlementSettings(-1, 1, 128).validate());
        assertThrows(IllegalArgumentException.class, () -> new SettlementSettings(256, 8, 128).validate());
        assertThrows(IllegalArgumentException.class, () -> new SettlementSettings(256, 1, 8).validate());
    }

    @Test void recruitmentBlockersNameEveryMissingPrerequisite() {
        assertEquals("", RecruitmentCheck.blocker(new RecruitmentCheck.Facts(true, 3, 3, true, true, true, true)));
        String all = RecruitmentCheck.blocker(new RecruitmentCheck.Facts(true, 1, 3, false, false, true, false));
        assertTrue(all.contains("citizen cap"), all);
        assertTrue(all.contains("total villager cap"), all);
        assertTrue(all.contains("bed"), all);
        assertTrue(all.contains("store (in one loaded storage at most) 1 bread"), all);
        assertEquals("", RecruitmentCheck.blocker(new RecruitmentCheck.Facts(true, 3, 3, true, true, false, false)),
            "a missing bed only blocks when the server requires beds");
        String scouting = RecruitmentCheck.blocker(new RecruitmentCheck.Facts(false, 3, 3, true, true, true, false));
        assertTrue(scouting.contains("not founded"), scouting);
        assertFalse(scouting.contains("bed"), "beds are only looked for inside a founded claim");
    }

    @Test void recruitmentObservationAlwaysExplainsAKingWithoutCitizens() {
        assertNotNull(RecruitmentCheck.observation(null, true));
        assertNull(RecruitmentCheck.observation(null, false));
        assertNull(RecruitmentCheck.observation("", false), "nothing to say when citizens exist and recruiting works");
        assertTrue(RecruitmentCheck.observation("", true).contains("would succeed"));
        assertTrue(RecruitmentCheck.observation("no bread", false).contains("blocked: no bread"));
        assertTrue(RecruitmentCheck.observation("no bread", true).contains("kingBehavior"));
    }

    @Test void recruitmentUpdatesJournalOnlyChangesAndWakeAKingWithoutCitizens() {
        KingdomState state = new KingdomState();
        state.nextReviewTick = 10_000;
        state.startingRecruitRemaining = 2;
        state.startingRecruitAttempts = 0;
        List<String> events = new ArrayList<>();
        RecruitmentCheck.update(state, "no bed", 100, (category, summary) -> events.add(summary));
        RecruitmentCheck.update(state, "no bed", 200, (category, summary) -> events.add(summary));
        assertEquals(1, events.size(), "an unchanged blocker is not journaled again");
        assertEquals(10_000, state.nextReviewTick, "a blocked King is not asked again");
        RecruitmentCheck.update(state, "", 300, (category, summary) -> events.add(summary));
        assertEquals(2, events.size());
        assertEquals(340, state.nextReviewTick, "becoming able to recruit wakes a King without citizens");
        assertEquals(1, state.startingRecruitAttempts, "exhausted starting recruitment gets another attempt");
        state.nextReviewTick = 10_000;
        RecruitmentCheck.update(state, "", 400, (category, summary) -> events.add(summary));
        assertEquals(10_000, state.nextReviewTick, "no repeated wake while nothing changes");
    }

    @Test void settleHandlerChecksRadiusAndSeparationAndRecordsTheOrder() {
        var config = ModConfiguration.defaults();
        var king = config.kings().getFirst();
        KingdomState kingdom = new KingdomState();
        kingdom.settlement = SettlementRecord.scouting("minecraft:overworld", 0, 0, 24000);
        KingdomState neighbour = new KingdomState();
        neighbour.claimEstablished = true;
        neighbour.centerX = 0;
        neighbour.centerZ = 300;
        List<String> events = new ArrayList<>();
        var context = new DecisionContext(null, config, king, kingdom, Map.of(king.id(), kingdom, "neighbour", neighbour),
            (id, category, summary) -> events.add(category));
        var handler = new SettleHandler();
        // Unusable sites are noted, not rejected, so the rest of the decision still applies.
        handler.prepare(context, JsonParser.parseString("{\"x\":200,\"z\":0}")).run(); // outside the scouting radius
        handler.prepare(context, JsonParser.parseString("{\"x\":0,\"z\":120}")).run(); // within another kingdom's separation
        assertFalse(kingdom.settlement.hasOrder(), "an unusable site is not ordered");
        Runnable apply = handler.prepare(context, JsonParser.parseString("{\"x\":0,\"z\":-100}"));
        assertFalse(kingdom.settlement.hasOrder(), "prepare must not mutate");
        apply.run();
        assertEquals(0, kingdom.settlement.orderX);
        assertEquals(-100, kingdom.settlement.orderZ);
        kingdom.settlement.settled();
        handler.prepare(context, JsonParser.parseString("{\"x\":0,\"z\":-100}")).run();
        assertEquals(List.of("settle_failed", "settle_failed", "settle_ignored"), events,
            "unusable sites are noted; a settle that arrives after founding is ignored, not a rejected decision");
    }

    private static SettlementRecord.Candidate candidate(int x, int z, int logs) {
        var site = new SettlementRecord.Candidate();
        site.x = x;
        site.z = z;
        site.y = 64;
        site.biome = "plains";
        site.logs = logs;
        site.ground = true;
        return site;
    }
}
