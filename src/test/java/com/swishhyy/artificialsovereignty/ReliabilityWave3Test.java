package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.construction.ConstructionRecords;
import com.swishhyy.artificialsovereignty.economy.ItemExchange;
import com.swishhyy.artificialsovereignty.memory.EventJournal;
import com.swishhyy.artificialsovereignty.memory.JournalWriter;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import com.swishhyy.artificialsovereignty.world.integrity.IntegrityStatus;
import com.swishhyy.artificialsovereignty.world.integrity.KingdomSnapshot;
import com.swishhyy.artificialsovereignty.world.integrity.OrphanKings;
import com.swishhyy.artificialsovereignty.world.integrity.ReservationReconciler;
import com.swishhyy.artificialsovereignty.world.integrity.RosterValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class ReliabilityWave3Test {
    private static final String KING_A = "00000000-0000-0000-0000-00000000000a";
    private static final String KING_B = "00000000-0000-0000-0000-00000000000b";
    private static final String CITIZEN_1 = "00000000-0000-0000-0000-000000000001";
    private static final String CITIZEN_2 = "00000000-0000-0000-0000-000000000002";

    private static CitizenState worker(String uuid) {
        var worker = new CitizenState();
        worker.uuid = uuid;
        return worker;
    }

    private static KingdomState kingdom(String king, String... workers) {
        var state = new KingdomState();
        state.kingUuid = king;
        for (String uuid : workers) state.workers.add(worker(uuid));
        return state;
    }

    private static List<String> uuids(KingdomState state) {
        return state.workers.stream().map(worker -> worker.uuid).toList();
    }

    // --- Roster validation -------------------------------------------------------------------

    @Test void rosterValidationRemovesMalformedDuplicateKingAndCrossKingdomEntries() {
        var a = kingdom(KING_A, CITIZEN_1, CITIZEN_1, "not-a-uuid", "1-1-1-1-1", KING_B);
        var b = kingdom(KING_B, CITIZEN_1, CITIZEN_2);
        b.workers.add(null);
        Map<String, KingdomState> kingdoms = new HashMap<>(Map.of("king_b", b, "king_a", a));

        var findings = RosterValidator.validate(kingdoms);

        assertEquals(List.of(CITIZEN_1), uuids(a), "the first kingdom by ID keeps a shared citizen");
        assertEquals(List.of(CITIZEN_2), uuids(b));
        assertEquals(6, findings.size(), findings.toString());
        assertTrue(findings.stream().allMatch(finding -> finding.category().equals("roster_repaired")));
        assertTrue(findings.stream().anyMatch(finding -> finding.summary().contains("already a citizen of king_a")));
        assertTrue(findings.stream().anyMatch(finding -> finding.summary().contains("it is the King of king_b")));
        assertTrue(findings.stream().anyMatch(finding -> finding.summary().contains("listed twice")));
    }

    @Test void rosterValidationOnlyReportsKingProblemsSoNoFreshKingIsSpawned() {
        var a = kingdom("garbage");
        var b = kingdom(KING_B);
        var c = kingdom(KING_B);
        var findings = RosterValidator.validate(new HashMap<>(Map.of("a", a, "b", b, "c", c)));
        assertEquals("garbage", a.kingUuid);
        assertEquals(KING_B, c.kingUuid);
        assertEquals(2, findings.size());
        assertTrue(findings.stream().allMatch(finding -> finding.category().equals("roster_unresolved")));
        assertTrue(findings.stream().anyMatch(finding -> finding.kingdomId().equals("c") && finding.summary().contains("King of b")));
    }

    @Test void cleanRosterIsUntouched() {
        var a = kingdom(KING_A, CITIZEN_1, CITIZEN_2);
        assertTrue(RosterValidator.validate(Map.of("a", a)).isEmpty());
        assertEquals(List.of(CITIZEN_1, CITIZEN_2), uuids(a));
        assertFalse(RosterValidator.wellFormed(null));
        assertTrue(RosterValidator.wellFormed(KING_A.toUpperCase()));
    }

    // --- Orphaned Kings ----------------------------------------------------------------------

    @Test void orphanKingIsATaggedVillagerNoKingdomNamesAsKing() {
        var kingdoms = Map.of("king_1", kingdom(KING_A, CITIZEN_1));
        Set<String> kingTags = Set.of(OrphanKings.KING_TAG, "as_king_1");
        assertFalse(OrphanKings.isOrphan(kingTags, KING_A, kingdoms), "the saved King is not an orphan");
        assertTrue(OrphanKings.isOrphan(kingTags, KING_B, kingdoms), "an old King left by a backup restore is");
        assertFalse(OrphanKings.isOrphan(Set.of("as_king_1"), CITIZEN_2, kingdoms), "untagged citizens are never touched");
        assertTrue(OrphanKings.isCitizen(CITIZEN_1, kingdoms));
        assertFalse(OrphanKings.isCitizen(KING_B, kingdoms));
        assertEquals("king_1", OrphanKings.kingdomTag(kingTags));
        assertNull(OrphanKings.kingdomTag(Set.of(OrphanKings.KING_TAG)));
    }

    // --- Transactional decisions -------------------------------------------------------------

    @Test void snapshotRestoresEveryKingdomInPlaceAfterAFailedApply() {
        var own = kingdom(KING_A, CITIZEN_1);
        own.objective = "before";
        own.inbox.add("hello");
        own.requestPending = true;
        var other = kingdom(KING_B);
        Map<String, KingdomState> kingdoms = new HashMap<>(Map.of("a", own, "b", other));
        var snapshot = KingdomSnapshot.capture(kingdoms);

        own.objective = "after";
        own.workers.add(worker(CITIZEN_2));
        own.inbox.clear();
        own.construction();
        own.members.put("Steve", "invited");
        other.inbox.add("a: war");

        snapshot.restore(kingdoms);

        assertSame(own, kingdoms.get("a"), "callers keep the same object");
        assertEquals("before", own.objective);
        assertEquals(List.of(CITIZEN_1), uuids(own));
        assertEquals(List.of("hello"), own.inbox);
        assertNull(own.construction, "a record created during the decision is cleared again");
        assertTrue(own.members.isEmpty());
        assertTrue(other.inbox.isEmpty(), "other kingdoms touched by treaties or war notices are restored too");
        assertTrue(own.requestPending, "transient session flags are kept");
    }

    // --- Reservations across a reload ----------------------------------------------------------

    @Test void reservationsAreSavedAndStaleHoldersDroppedAfterReload(@TempDir Path directory) throws Exception {
        var state = kingdom(KING_A, CITIZEN_1);
        state.construction = new ConstructionRecords();
        state.construction.storage().reservations().reserve("depot", "minecraft:oak_planks", CITIZEN_1, 10, 20, 1_000);
        state.construction.storage().reservations().reserve("depot", "minecraft:oak_planks", CITIZEN_2, 5, 20, 1_000);
        var project = new ConstructionProject();
        project.id = "hall";
        state.construction.projects.put("hall", project);
        assertEquals(0, project.reservations().reserve(CITIZEN_1, List.of(0, 1), 1_000));
        assertEquals(1, project.reservations().reserve(CITIZEN_2, List.of(0, 1), 1_000));
        Path file = directory.resolve("artificial-sovereignty.json");
        WorldStateStore.save(file, Map.of("a", state), 0);

        // CITIZEN_2 died before the restart and is no longer on the roster.
        var loaded = WorldStateStore.load(file, 0).kingdoms().get("a");
        assertEquals(2, ReservationReconciler.reconcile(loaded));
        var holds = loaded.construction.storage().reservations();
        assertEquals(10, holds.reservedByOthers("depot", "minecraft:oak_planks", "someone", 1_500), "the mid-walk hauler keeps its claim");
        var leases = loaded.construction.projects.get("hall").reservations();
        assertEquals(1, leases.reserve("newcomer", List.of(0, 1), 1_500), "the dead builder's position is free again");
        assertEquals(0, ReservationReconciler.reconcile(kingdom(KING_A)), "kingdoms without construction need nothing");
    }

    @Test void savesAreCompact(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        WorldStateStore.save(file, Map.of("a", kingdom(KING_A, CITIZEN_1)), 0);
        String text = Files.readString(file);
        assertEquals(1, text.strip().lines().count(), "no pretty printing");
        assertEquals(KING_A, WorldStateStore.load(file, 0).kingdoms().get("a").kingUuid);
    }

    // --- Journal -----------------------------------------------------------------------------

    @Test void journalWritesInOrderOffThreadAndFlushes(@TempDir Path directory) throws Exception {
        AtomicReference<Exception> failure = new AtomicReference<>();
        var writer = new JournalWriter(failure::set);
        for (int i = 0; i < 200; i++) assertTrue(writer.append(directory, "king_1", i, "citizen_death", "citizen " + i));
        writer.flush();
        assertNull(failure.get());
        var events = new EventJournal(directory, "king_1").tail(1 << 20).events();
        assertEquals(200, events.size());
        for (int i = 0; i < 200; i++) assertEquals("citizen " + i, events.get(i).summary());
        assertEquals(0, writer.dropped());
    }

    @Test void memoryKeepsDayFilesUnderTheCapAndFoldsOldDaysIntoSummaries(@TempDir Path directory) throws Exception {
        var journal = new EventJournal(directory, "king_1", 8_000);
        for (int i = 0; i < 200; i++) journal.append(EventJournal.line(java.time.Instant.EPOCH, "king_1", i / 10, "observation", "event " + i));
        var shortTerm = directory.resolve("king_1/short-term");
        assertTrue(Files.exists(shortTerm.resolve("day-0019.md")), "one Markdown file per day");
        assertFalse(Files.exists(shortTerm.resolve("day-0000.md")), "the oldest days are cleared past the cap");
        long total = 0;
        try (var files = Files.list(shortTerm)) { for (Path file : files.toList()) total += Files.size(file); }
        assertTrue(total <= 8_000 + 1_000, "short-term memory stays near its cap: " + total);
        assertTrue(Files.readString(directory.resolve("king_1/long-term/day-summaries.md")).contains("- Day 0: 10 events: observation=10"));
        // Day 0 is only in the summaries now, a recent day in detail.
        var oldDay = journal.search(com.swishhyy.artificialsovereignty.memory.RecallQuery.parse(
            com.google.gson.JsonParser.parseString("{\"query\":\"event\",\"toDay\":0}")), null);
        assertEquals("day_summary", oldDay.events().getFirst().category(), oldDay.toString());
        var recent = journal.search(com.swishhyy.artificialsovereignty.memory.RecallQuery.parse(
            com.google.gson.JsonParser.parseString("{\"query\":\"event 199\"}")), null);
        assertEquals(1, recent.events().size(), recent.toString());
        var tail = journal.tail(1_500);
        assertEquals("event 199", tail.events().getLast().summary());
        assertTrue(tail.truncated());
        int first = Integer.parseInt(tail.events().getFirst().summary().substring("event ".length()));
        for (int i = 0; i < tail.events().size(); i++) assertEquals("event " + (first + i), tail.events().get(i).summary());
    }

    @Test void importantEventsAreAlsoKeptInLongTermFiles(@TempDir Path directory) throws Exception {
        var journal = new EventJournal(directory, "king_1");
        journal.append("king_1", 3, "king_death", "the King fell");
        journal.append("king_1", 3, "founding", "claim founded");
        journal.append("king_1", 3, "recruitment", "recruited Ulia");
        journal.append("king_1", 3, "observation", "saw a cow");
        journal.append("king_1", 3, "decision_note", "shape adjusted");
        String history = Files.readString(directory.resolve("king_1/long-term/history.md"));
        String misc = Files.readString(directory.resolve("king_1/long-term/misc.md"));
        assertTrue(history.contains("[king_death] the King fell") && history.contains("[founding] claim founded"), history);
        assertTrue(misc.contains("[recruitment] recruited Ulia") && !misc.contains("cow") && !misc.contains("shape adjusted"), misc);
        assertTrue(Files.readString(directory.resolve("king_1/short-term/day-0003.md")).contains("saw a cow"));
    }

    @Test void oldJsonJournalsAreConvertedOnceAndKeptAsBackup(@TempDir Path data) throws Exception {
        var old = Files.createDirectories(data.resolve("as-events"));
        Files.writeString(old.resolve("king_1.1.jsonl"), "{\"timestamp\":\"2026-01-01T00:00:00Z\",\"kingId\":\"king_1\",\"day\":1,\"category\":\"recruitment\",\"summary\":\"older\"}\n");
        Files.writeString(old.resolve("king_1.jsonl"), "{\"timestamp\":\"2026-01-02T00:00:00Z\",\"kingId\":\"king_1\",\"day\":2,\"category\":\"founding\",\"summary\":\"newer\"}\ntorn{");
        Files.writeString(old.resolve("king_1.days.jsonl"), "{\"day\":0,\"events\":3,\"counts\":{\"spawn\":3},\"notable\":[\"spawn: hello\"]}\n");
        String result = com.swishhyy.artificialsovereignty.memory.MemoryMigration.convert(data);
        assertTrue(result.contains("Converted 3"), result);
        assertFalse(Files.exists(old));
        assertTrue(Files.exists(data.resolve("as-events-backup/king_1.jsonl")), "the old journals are kept");
        var events = new EventJournal(data.resolve(EventJournal.DIRECTORY), "king_1").tail(1 << 20).events();
        assertEquals(List.of("older", "newer"), events.stream().map(EventJournal.Event::summary).toList());
        assertTrue(Files.readString(data.resolve(EventJournal.DIRECTORY).resolve("king_1/long-term/day-summaries.md")).contains("- Day 0: 3 events: spawn=3; spawn: hello"));
        assertNull(com.swishhyy.artificialsovereignty.memory.MemoryMigration.convert(data), "runs once");
    }

    // --- Diagnostics -------------------------------------------------------------------------

    @Test void integrityStatusExplainsRecoveryInactivityAndRepairs() {
        var status = new IntegrityStatus();
        assertTrue(status.lines(0).isEmpty());
        assertEquals("clean load, no repairs", status.summary(0));
        status.inactive("Kingdom save is not a JSON object; no loadable backup");
        status.recovered("state file unreadable; restored from backup 1.json");
        status.roster(List.of(new RosterValidator.Finding("a", "roster_repaired", "x"), new RosterValidator.Finding("a", "roster_unresolved", "y")));
        status.orphanKingRetired();
        status.decisionRolledBack();
        String text = String.join("\n", status.lines(3));
        assertTrue(text.contains("INACTIVE"));
        assertTrue(text.contains("restored from backup 1.json"));
        assertTrue(text.contains("Roster repairs at load: 1"));
        assertTrue(text.contains("needing an administrator: 1"));
        assertTrue(text.contains("Orphaned King villagers retired: 1"));
        assertTrue(text.contains("rolled back"));
        assertTrue(text.contains("dropped because the disk fell behind: 3"));
        status.reset();
        assertTrue(status.lines(0).isEmpty());
    }

    // --- Station transactions (craft, furnace, smith, stonecut) ------------------------------

    /** A slot inventory like a villager's: fixed slots, one item kind per slot, a stack limit per item. */
    private static final class Slots implements ItemExchange.Stock<String> {
        private final String[] items;
        private final int[] counts;
        private final Map<String, Integer> stackLimits;

        Slots(int size, Map<String, Integer> stackLimits) {
            items = new String[size];
            counts = new int[size];
            this.stackLimits = stackLimits;
        }

        Slots with(String item, int count) {
            put(item, count);
            return this;
        }

        private int limit(String item) {
            return stackLimits.getOrDefault(item, 64);
        }

        @Override public int count(String item) {
            int total = 0;
            for (int i = 0; i < items.length; i++) if (item.equals(items[i])) total += counts[i];
            return total;
        }

        @Override public int capacity(String item) {
            int room = 0;
            for (int i = 0; i < items.length; i++) {
                if (items[i] == null) room += limit(item);
                else if (items[i].equals(item)) room += limit(item) - counts[i];
            }
            return room;
        }

        @Override public void take(String item, int count) {
            if (count(item) < count) throw new AssertionError("debit without a prior check");
            for (int i = 0; i < items.length && count > 0; i++) {
                if (!item.equals(items[i])) continue;
                int removed = Math.min(count, counts[i]);
                counts[i] -= removed;
                count -= removed;
                if (counts[i] == 0) items[i] = null;
            }
        }

        @Override public void put(String item, int count) {
            if (capacity(item) < count) throw new AssertionError("credit without a prior check");
            for (int i = 0; i < items.length && count > 0; i++) {
                if (items[i] != null && !items[i].equals(item)) continue;
                int added = Math.min(count, limit(item) - counts[i]);
                items[i] = item;
                counts[i] += added;
                count -= added;
            }
        }

        Map<String, Integer> totals() {
            Map<String, Integer> totals = new HashMap<>();
            for (int i = 0; i < items.length; i++) if (items[i] != null) totals.merge(items[i], counts[i], Integer::sum);
            return totals;
        }
    }

    @Test void craftingIntoAFullInventoryChangesNothing() {
        // craft / craft grid: 1 log -> 4 planks; every slot is full of something else.
        var full = new Slots(2, Map.of()).with("oak_log", 64).with("cobblestone", 64);
        var before = full.totals();
        assertFalse(ItemExchange.exchange(full, Map.of("oak_log", 1), "oak_planks", 4));
        assertEquals(before, full.totals(), "no input consumed and no output produced");
    }

    @Test void craftingWithMissingInputsChangesNothing() {
        var inventory = new Slots(4, Map.of()).with("iron_ingot", 2).with("stick", 2);
        var before = inventory.totals();
        // smith / iron_pickaxe-style multi-input: 3 ingots needed, 2 carried.
        assertFalse(ItemExchange.exchange(inventory, Map.of("iron_ingot", 3, "stick", 2), "iron_pickaxe", 1));
        assertFalse(ItemExchange.exchange(inventory, Map.of(), "air", 1), "no inputs is never free output");
        assertFalse(ItemExchange.exchange(inventory, Map.of("stick", 0), "stick", 1), "zero-count inputs are rejected");
        assertEquals(before, inventory.totals());
    }

    @Test void successfulExchangesConserveItems() {
        // stonecut: 1 stone -> 2 slabs; the output tops up a partial stack and spills into a free slot.
        var inventory = new Slots(3, Map.of()).with("stone", 1).with("stone_slab", 63);
        assertTrue(ItemExchange.exchange(inventory, Map.of("stone", 1), "stone_slab", 2));
        assertEquals(Map.of("stone_slab", 65), inventory.totals());
        // smith: template + base + addition consumed once each for one upgraded item.
        var smith = new Slots(4, Map.of("netherite_sword", 1)).with("template", 1).with("diamond_sword", 1).with("netherite_ingot", 1);
        assertTrue(ItemExchange.exchange(smith, Map.of("template", 1, "diamond_sword", 1, "netherite_ingot", 1), "netherite_sword", 1));
        assertEquals(Map.of("netherite_sword", 1), smith.totals());
    }

    @Test void unstackableOutputNeedsAFreeSlotEvenWhenInputsWouldFreeOne() {
        // The capacity check runs before inputs are consumed: conservative, never a loss.
        var inventory = new Slots(1, Map.of("diamond_sword", 1)).with("diamond", 2);
        assertFalse(ItemExchange.exchange(inventory, Map.of("diamond", 2), "diamond_sword", 1));
        assertEquals(Map.of("diamond", 2), inventory.totals());
    }

    @Test void furnaceMovesNeverDuplicateOrDelete() {
        var villager = new Slots(1, Map.of()).with("cobblestone", 64);
        var output = new Slots(1, Map.of()).with("iron_ingot", 3);
        // collect into a full villager inventory: the ingot stays in the furnace.
        assertFalse(ItemExchange.move(output, villager, "iron_ingot", 1));
        assertEquals(Map.of("iron_ingot", 3), output.totals());
        assertEquals(Map.of("cobblestone", 64), villager.totals());

        // input into a full furnace slot: nothing leaves the villager.
        var inputSlot = new Slots(1, Map.of()).with("raw_iron", 64);
        var carrier = new Slots(2, Map.of()).with("raw_iron", 5);
        assertFalse(ItemExchange.move(carrier, inputSlot, "raw_iron", 1));
        assertEquals(Map.of("raw_iron", 5), carrier.totals());

        // a successful move conserves the total; moving within one stock or nothing is refused.
        var space = new Slots(2, Map.of());
        assertTrue(ItemExchange.move(output, space, "iron_ingot", 1));
        assertEquals(2, output.count("iron_ingot"));
        assertEquals(1, space.count("iron_ingot"));
        assertFalse(ItemExchange.move(space, space, "iron_ingot", 1));
        assertFalse(ItemExchange.move(output, space, "iron_ingot", 0));
        assertFalse(ItemExchange.move(space, output, "iron_ingot", 5), "cannot move more than is there");
    }

    @Test void exchangeWorksOnASingleSlotFurnaceStockWithStackLimits() {
        // A lava bucket stacks to 1: a second one never fits in the fuel slot.
        var fuel = new Slots(1, Map.of("lava_bucket", 1)).with("lava_bucket", 1);
        var carrier = new Slots(2, Map.of("lava_bucket", 1)).with("lava_bucket", 1);
        assertFalse(ItemExchange.move(carrier, fuel, "lava_bucket", 1));
        List<String> unchanged = new ArrayList<>(List.of(fuel.totals().toString(), carrier.totals().toString()));
        assertEquals(List.of("{lava_bucket=1}", "{lava_bucket=1}"), unchanged);
    }
}
