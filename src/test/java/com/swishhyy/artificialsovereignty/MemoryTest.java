package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.memory.EventImportance;
import com.swishhyy.artificialsovereignty.memory.EventJournal;
import com.swishhyy.artificialsovereignty.memory.KingdomMemory;
import com.swishhyy.artificialsovereignty.memory.MemoryEvent;
import com.swishhyy.artificialsovereignty.memory.Recall;
import com.swishhyy.artificialsovereignty.memory.RecallQuery;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class MemoryTest {
    private static RecallQuery query(String json) {
        return RecallQuery.parse(JsonParser.parseString(json));
    }

    private static final EventJournal.Tail NO_JOURNAL = new EventJournal.Tail(List.of(), 0, false);

    @Test void classifiesImportanceWithUnknownCategoriesKeptVisible() {
        assertEquals(EventImportance.CRITICAL, EventImportance.of("king_death"));
        assertEquals(EventImportance.CRITICAL, EventImportance.of("succession"));
        assertEquals(EventImportance.CRITICAL, EventImportance.of("war_declared"));
        assertEquals(EventImportance.NOTABLE, EventImportance.of("citizen_death"));
        assertEquals(EventImportance.NOTABLE, EventImportance.of("treaty"));
        assertEquals(EventImportance.NOTABLE, EventImportance.of("decision_rejected"));
        assertEquals(EventImportance.NOTABLE, EventImportance.of("some_future_feature"));
        assertEquals(EventImportance.NOTABLE, EventImportance.of("warehouse_full"));
        assertEquals(EventImportance.ROUTINE, EventImportance.of("observation"));
        assertEquals(EventImportance.ROUTINE, EventImportance.of("action_failure"));
    }

    @Test void recentBufferIsBoundedAndRoutineNeverReachesLongTerm() {
        var memory = new KingdomMemory();
        for (int i = 0; i < KingdomMemory.RECENT_EVENTS * 3; i++) memory.record(1, "observation", "saw " + i);
        assertEquals(KingdomMemory.RECENT_EVENTS, memory.events().size());
        assertEquals("saw " + (KingdomMemory.RECENT_EVENTS * 3 - 1), memory.events().getLast().summary());
    }

    @Test void compactionEvictsOldestLeastImportantFirst() {
        var memory = new KingdomMemory();
        memory.record(0, "king_death", "first sovereign died");
        for (int i = 0; i < KingdomMemory.LONG_TERM_EVENTS + 10; i++) memory.record(i, "citizen_death", "citizen " + i);
        // Flush the recent buffer so only the long-term log remains visible.
        for (int i = 0; i < KingdomMemory.RECENT_EVENTS; i++) memory.record(500, "observation", "noise");
        var kept = memory.events().stream().filter(e -> e.importance() != EventImportance.ROUTINE).toList();
        assertEquals(KingdomMemory.LONG_TERM_EVENTS, kept.size());
        assertEquals("king_death", kept.getFirst().category(), "critical event outlives newer notable ones");
        assertFalse(kept.stream().anyMatch(e -> e.summary().equals("citizen 0")));
        assertTrue(kept.stream().anyMatch(e -> e.summary().equals("citizen " + (KingdomMemory.LONG_TERM_EVENTS + 9))));
    }

    @Test void oneFrequentCategoryCannotEvictRarerOnes() {
        var memory = new KingdomMemory();
        memory.record(0, "citizen_death", "the only death");
        for (int i = 0; i < 200; i++) memory.record(1, "diplomacy", "spam " + i);
        assertTrue(memory.events().stream().anyMatch(e -> e.summary().equals("the only death")));
    }

    @Test void criticalEventsCannotLockOutNotableOnes() {
        var memory = new KingdomMemory();
        for (int i = 0; i < KingdomMemory.LONG_TERM_EVENTS + 5; i++) memory.record(i, "war_battle", "battle " + i);
        memory.record(200, "recruitment", "new citizen");
        assertTrue(memory.digest(KingdomMemory.DIGEST_CHARACTERS).contains("new citizen"));
    }

    @Test void digestStaysWithinBudgetAndPrefersRecentImportantEvents() {
        var memory = new KingdomMemory();
        memory.record(1, "citizen_death", "x".repeat(5000));
        for (int i = 0; i < 40; i++) memory.record(2, "recruitment", "recruit " + i);
        for (int i = 0; i < 40; i++) memory.record(3, "observation", "o");
        for (String routine : List.of("visitor", "damage", "shortage", "tax", "donation", "llm_error", "template"))
            memory.record(3, routine, "r");
        String digest = memory.digest(400);
        assertTrue(digest.length() <= 400, digest);
        assertTrue(digest.contains("recruit 39"));
        assertTrue(digest.contains("older important events; use recall"));
        assertTrue(digest.contains("routine since day 3:") && digest.contains("observation x40"), digest);
        assertFalse(digest.contains("xxxxx"));
        for (int i = 0; i < 300; i++) memory.record(4, "observation", "o");
        assertTrue(memory.digest(50).length() <= 50);
    }

    @Test void recallFiltersByTextCategoryAndDaysAndLimit() {
        var memory = new KingdomMemory();
        memory.record(2, "citizen_death", "Farmer Ann fell in lava");
        memory.record(5, "citizen_death", "Miner Bob drowned");
        memory.record(7, "trade", "Bob traded wheat");
        memory.record(9, "citizen_death", "Guard Cid was shot");
        String bob = Recall.answer(query("{\"query\":\"BOB\",\"category\":\"citizen_death\"}"), memory, NO_JOURNAL);
        assertTrue(bob.contains("1 matches") && bob.contains("Miner Bob"), bob);
        String days = Recall.answer(query("{\"query\":\"\",\"fromDay\":5,\"toDay\":9,\"limit\":2}"), memory, NO_JOURNAL);
        assertTrue(days.contains("3 matches, showing the newest 2"), days);
        assertTrue(days.contains("Bob traded") && days.contains("Guard Cid") && !days.contains("Miner Bob"), days);
        assertTrue(Recall.answer(query("{\"query\":\".*\"}"), memory, NO_JOURNAL).contains("0 matches"), "query is literal text");
    }

    @Test void recallRejectsMalformedQueries() {
        for (String bad : List.of("[]", "{}", "{\"query\":1}", "{\"query\":\"a\",\"limit\":21}", "{\"query\":\"a\",\"limit\":0}",
            "{\"query\":\"a\",\"fromDay\":5,\"toDay\":2}", "{\"query\":\"a\",\"fromDay\":1.5}", "{\"query\":\"a\",\"category\":\"Bad!\"}",
            "{\"query\":\"a\",\"extra\":1}", "{\"query\":\"" + "q".repeat(RecallQuery.MAX_QUERY + 1) + "\"}"))
            assertThrows(IllegalArgumentException.class, () -> query(bad), bad);
    }

    @Test void journalTailIsBoundedSkipsPartialAndMalformedLinesAndMergesWithMemory(@TempDir Path directory) throws Exception {
        var journal = new EventJournal(directory, "king_1");
        for (int i = 0; i < 2000; i++) journal.append("king_1", i, "citizen_death", "citizen " + i);
        Files.writeString(directory.resolve("king_1.jsonl"), "not json\n{\"timestamp\":\"2020-01-01T00:00:00Z\",\"category\":\"recruitment\",\"summary\":\"legacy line\"}\n",
            StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        var tail = journal.tail(4096);
        assertTrue(tail.truncated());
        assertEquals(1, tail.unreadable());
        assertTrue(tail.events().size() < 100);
        assertEquals("legacy line", tail.events().getLast().summary());
        assertNull(tail.events().getLast().day());

        var memory = new KingdomMemory();
        memory.record(1999, "citizen_death", "citizen 1999");
        String all = Recall.answer(query("{\"query\":\"citizen 1999\"}"), memory, tail);
        assertTrue(all.contains("1 matches"), "memory and journal copies are merged: " + all);
        assertTrue(all.contains("only the most recent journal was searched") && all.contains("1 unreadable"), all);
        assertTrue(Recall.answer(query("{\"query\":\"legacy\",\"fromDay\":0}"), memory, tail).contains("0 matches"),
            "lines without a day never match a day filter");
        assertEquals(new EventJournal.Tail(List.of(), 0, false), new EventJournal(directory, "absent").tail(4096));
    }

    @Test void successionResetsPersonalMemoryAndHidesUninheritedJournal() {
        var inherited = new KingdomMemory();
        assertFalse(inherited.onSuccession(1, true, Instant.EPOCH), "first sighting never resets");
        inherited.record(1, "citizen_death", "old reign");
        inherited.record(1, "observation", "old impression");
        inherited.setRecallNote("old answer");
        assertTrue(inherited.onSuccession(2, true, Instant.EPOCH));
        assertFalse(inherited.onSuccession(2, true, Instant.EPOCH), "idempotent");
        assertEquals("", inherited.recallNote());
        assertEquals(List.of(new MemoryEvent(1, "citizen_death", "old reign")), inherited.events());

        var fresh = new KingdomMemory();
        fresh.onSuccession(1, false, Instant.EPOCH);
        fresh.record(1, "citizen_death", "old reign");
        Instant reign = Instant.parse("2026-01-02T00:00:00Z");
        assertTrue(fresh.onSuccession(2, false, reign));
        assertTrue(fresh.events().isEmpty());
        var journal = new EventJournal.Tail(List.of(
            new EventJournal.Event("2026-01-01T00:00:00Z", "king_1", 1L, "citizen_death", "old reign"),
            new EventJournal.Event("2026-01-03T00:00:00Z", "king_1", 4L, "citizen_death", "new reign")), 0, false);
        String answer = Recall.answer(query("{\"query\":\"reign\"}"), fresh, journal);
        assertTrue(answer.contains("new reign") && !answer.contains("old reign"), answer);
    }

    @Test void memoryRoundTripsAndOldSavesLoadWithoutIt(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        Files.writeString(file, "{\"formatVersion\":2,\"kingdoms\":{\"king_1\":{\"objective\":\"old\",\"history\":\"legacy\"}}}");
        KingdomState old = WorldStateStore.load(file, 0).kingdoms().get("king_1");
        assertNull(old.eventMemory);
        assertEquals("", old.eventMemory().digest(100));

        old.eventMemory().record(3, "succession", "New sovereign");
        old.eventMemory().setRecallNote("note");
        WorldStateStore.save(file, Map.of("king_1", old), 1_000);
        KingdomState loaded = WorldStateStore.load(file, 2_000).kingdoms().get("king_1");
        assertEquals(List.of(new MemoryEvent(3, "succession", "New sovereign")), loaded.eventMemory().events().stream().distinct().toList());
        assertEquals("note", loaded.eventMemory().recallNote());
    }
}
