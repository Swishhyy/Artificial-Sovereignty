package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.llm.KingDecision;
import com.swishhyy.artificialsovereignty.management.DepartmentOrder;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.management.Task;
import com.swishhyy.artificialsovereignty.management.TaskOrder;
import com.swishhyy.artificialsovereignty.management.TaskStatus;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ManagementTest {
    private static final String A = "00000000-0000-0000-0000-00000000000a";
    private static final String B = "00000000-0000-0000-0000-00000000000b";
    private static final String C = "00000000-0000-0000-0000-00000000000c";
    private static final String D = "00000000-0000-0000-0000-00000000000d";

    private static void tasks(Management board, String json, long day) {
        board.applyTaskOrders(TaskOrder.parseAll(JsonParser.parseString(json)), day);
    }

    private static void departments(Management board, String json) {
        board.applyDepartmentOrders(DepartmentOrder.parseAll(JsonParser.parseString(json)));
    }

    private static Map<String, String> idle(String... citizens) {
        Map<String, String> activity = new HashMap<>();
        for (String citizen : citizens) activity.put(citizen, null);
        return activity;
    }

    private static Management.RoundInput input(Map<String, String> activity, Map<String, Integer> carried) {
        return new Management.RoundInput(activity, Map.of(), carried, Map.of(), 0);
    }

    @Test void claimIsExclusiveAndOneTaskPerWorker() {
        var board = new Management();
        tasks(board, "[{\"id\":\"a\",\"description\":\"dig\",\"priority\":3},{\"id\":\"b\",\"description\":\"farm\",\"priority\":7}]", 0);
        Task first = board.claim(A, template -> true);
        assertEquals("b", first.id);
        assertSame(first, board.claim(A, template -> true), "a worker keeps the task it holds");
        assertEquals("a", board.claim(B, template -> true).id);
        assertNull(board.claim(C, template -> true), "claimed tasks are reserved");
        board.finish(A, true, "ok", 1);
        assertEquals(TaskStatus.DONE, board.tasks.get("b").status);
        assertThrows(IllegalArgumentException.class, () -> board.finish(A, true, null, 1));
    }

    @Test void claimRespectsDependenciesAssigneeDepartmentAndTemplates() {
        var board = new Management();
        departments(board, "{\"farm\":{\"members\":[\"" + A + "\"]}}");
        tasks(board, "[{\"id\":\"base\",\"description\":\"x\",\"priority\":0},"
            + "{\"id\":\"next\",\"description\":\"x\",\"priority\":9,\"dependsOn\":[\"base\"]},"
            + "{\"id\":\"farm_only\",\"description\":\"x\",\"priority\":8,\"department\":\"farm\"},"
            + "{\"id\":\"for_b\",\"description\":\"x\",\"priority\":7,\"assignee\":\"" + B + "\"},"
            + "{\"id\":\"templated\",\"description\":\"x\",\"priority\":6,\"template\":\"missing\"}]", 0);
        assertEquals("for_b", board.claim(B, template -> false).id);
        assertEquals("farm_only", board.claim(A, template -> false).id);
        assertEquals("base", board.claim(C, template -> false).id, "missing template and blocked dependency are skipped");
        board.finish(C, false, "no tools", 2);
        assertNull(board.claim(D, template -> false), "a failed dependency blocks its dependents");
        assertTrue(board.recentFailures.getFirst().contains("no tools"));
        assertEquals("templated", board.claim(D, template -> true).id);
    }

    @Test void dependencyCyclesAndUnknownDependenciesAreRejected() {
        var board = new Management();
        tasks(board, "[{\"id\":\"a\",\"description\":\"x\"},{\"id\":\"b\",\"description\":\"x\",\"dependsOn\":[\"a\"]}]", 0);
        assertThrows(IllegalArgumentException.class, () -> tasks(board.copy(), "[{\"id\":\"a\",\"description\":\"x\",\"dependsOn\":[\"b\"]}]", 0));
        assertThrows(IllegalArgumentException.class, () -> tasks(board.copy(), "[{\"id\":\"c\",\"description\":\"x\",\"dependsOn\":[\"zz\"]}]", 0));
        assertThrows(IllegalArgumentException.class, () -> TaskOrder.parseAll(JsonParser.parseString("[{\"id\":\"a\",\"description\":\"x\",\"dependsOn\":[\"a\"]}]")));
    }

    @Test void boundsAndStrictFieldsAreEnforced() {
        var board = new Management();
        for (int batch = 0; batch < 4; batch++) {
            StringBuilder json = new StringBuilder("[");
            for (int i = 0; i < 32; i++) json.append(i == 0 ? "" : ",").append("{\"id\":\"t").append(batch).append('_').append(i).append("\",\"description\":\"x\"}");
            tasks(board, json.append(']').toString(), 0);
        }
        assertThrows(IllegalArgumentException.class, () -> tasks(board, "[{\"id\":\"extra\",\"description\":\"x\"}]", 0));
        for (String bad : new String[] {"[{\"id\":\"a\"}]", "[{\"id\":\"A!\",\"description\":\"x\"}]",
                "[{\"id\":\"a\",\"description\":\"x\",\"priority\":10}]", "[{\"id\":\"a\",\"description\":\"x\",\"assignee\":\"op\"}]",
                "[{\"id\":\"a\",\"description\":\"x\",\"requires\":{\"bread\":0}}]", "[{\"id\":\"a\",\"description\":\"x\",\"command\":\"/op\"}]",
                "[{\"op\":\"delete\",\"id\":\"a\"}]"})
            assertThrows(IllegalArgumentException.class, () -> TaskOrder.parseAll(JsonParser.parseString(bad)), bad);
    }

    @Test void cancelReleaseAndReopen() {
        var board = new Management();
        tasks(board, "[{\"id\":\"a\",\"description\":\"x\"}]", 0);
        board.claim(A, template -> true);
        tasks(board, "[{\"op\":\"release\",\"id\":\"a\"}]", 1);
        assertEquals(TaskStatus.OPEN, board.tasks.get("a").status);
        tasks(board, "[{\"op\":\"cancel\",\"id\":\"a\"}]", 1);
        assertEquals(TaskStatus.CANCELLED, board.tasks.get("a").status);
        assertThrows(IllegalArgumentException.class, () -> tasks(board, "[{\"op\":\"cancel\",\"id\":\"a\"}]", 1));
        tasks(board, "[{\"id\":\"a\",\"description\":\"again\"}]", 2);
        assertEquals(TaskStatus.OPEN, board.tasks.get("a").status);
    }

    @Test void deadlinesMarkOverdueTasks() {
        var board = new Management();
        tasks(board, "[{\"id\":\"late\",\"description\":\"x\",\"deadlineDay\":3},{\"id\":\"soon\",\"description\":\"x\",\"deadlineDay\":2,\"priority\":5}]", 0);
        assertFalse(board.tasks.get("late").overdue(3));
        assertTrue(board.tasks.get("late").overdue(4));
        assertEquals("soon", board.claim(A, template -> true).id, "equal priority prefers the earlier deadline");
        assertTrue(board.summary(4, idle(), template -> true).contains("overdue [late(day 3), soon(day 2)]"));
        board.finish(A, true, null, 4);
        assertFalse(board.tasks.get("soon").overdue(9), "closed tasks are never overdue");
    }

    @Test void citizenBelongsToOneDepartmentAndOfficersMustBeMembers() {
        var board = new Management();
        departments(board, "{\"farm\":{\"members\":[\"" + A + "\"]}}");
        assertThrows(IllegalArgumentException.class, () -> board.copy().applyDepartmentOrders(DepartmentOrder.parseAll(
            JsonParser.parseString("{\"mine\":{\"members\":[\"" + A + "\"]}}"))));
        assertThrows(IllegalArgumentException.class, () -> DepartmentOrder.parseAll(JsonParser.parseString(
            "{\"mine\":{\"members\":[\"" + B + "\"],\"officers\":[\"" + C + "\"]}}")));
        assertThrows(IllegalArgumentException.class, () -> DepartmentOrder.parseAll(JsonParser.parseString(
            "{\"mine\":{\"members\":[\"" + B + "\"],\"permissions\":[\"op\"]}}")));
        departments(board, "{\"farm\":null,\"mine\":{\"members\":[\"" + A + "\"]}}");
        assertEquals("mine", board.departmentOf(A));
    }

    @Test void officerRoundStaysInsideItsDepartmentAndQuota() {
        var board = new Management();
        departments(board, "{\"farm\":{\"members\":[\"" + A + "\",\"" + B + "\",\"" + C + "\"],\"officers\":[\"" + A + "\"],"
            + "\"permissions\":[\"assign_idle\",\"release_missing\",\"report\"],\"workerQuota\":1,\"defaultTemplate\":\"farm_v1\"},"
            + "\"mine\":{\"members\":[\"" + D + "\"]}}");
        tasks(board, "[{\"id\":\"f\",\"description\":\"x\",\"department\":\"farm\",\"requires\":{\"wheat_seeds\":4}},{\"id\":\"m\",\"description\":\"x\"}]", 0);
        board.claim(B, template -> true);
        board.claim(D, template -> true);
        Map<String, String> activity = idle(A, C, D);
        var round = board.manage(A, input(activity, Map.of("minecraft:wheat_seeds", 1)), template -> true, 1);
        assertEquals(Map.of(C, "farm_v1"), round.assign(), "only own idle members, never the officer, up to quota");
        assertEquals(java.util.List.of("f"), round.released(), "dead member's task reopens; other department untouched");
        assertEquals(TaskStatus.CLAIMED, board.tasks.get("m").status);
        assertTrue(board.summary(1, idle(A, C), template -> true).contains("claimed by dead citizens [m]"));
        assertTrue(round.report().contains("officer and storage lack {minecraft:wheat_seeds=3}"), round.report());
        activity.put(C, "farm_v1");
        assertTrue(board.manage(A, input(activity, Map.of()), template -> true, 1).assign().isEmpty(), "quota already filled");
        assertThrows(IllegalArgumentException.class, () -> board.manage(C, input(activity, Map.of()), template -> true, 1), "members are not officers");
        assertThrows(IllegalArgumentException.class, () -> board.manage(D, input(activity, Map.of()), template -> true, 1));
    }

    @Test void permissionsGateEachOfficerOperation() {
        var board = new Management();
        departments(board, "{\"farm\":{\"members\":[\"" + A + "\",\"" + B + "\"],\"officers\":[\"" + A + "\"],\"permissions\":[\"report\"],\"defaultTemplate\":\"farm_v1\"}}");
        tasks(board, "[{\"id\":\"f\",\"description\":\"x\",\"department\":\"farm\"}]", 0);
        board.claim(B, template -> true);
        var round = board.manage(A, input(idle(A), Map.of()), template -> true, 1);
        assertTrue(round.assign().isEmpty());
        assertTrue(round.released().isEmpty());
        assertNotNull(board.departments.get("farm").lastReport);
        departments(board, "{\"farm\":{\"members\":[\"" + A + "\"],\"officers\":[\"" + A + "\"]}}");
        assertNotNull(board.departments.get("farm").lastReport, "redefining a department keeps its last report");
        assertThrows(IllegalArgumentException.class, () -> board.manage(A, input(idle(A), Map.of()), template -> true, 1));
    }

    @Test void decisionFieldsAreRegisteredAndValidated() {
        KingDecision.parse("{\"tasks\":[{\"id\":\"a\",\"description\":\"x\"}],\"departments\":{\"farm\":{\"members\":[]}}}");
        assertThrows(IllegalArgumentException.class, () -> KingDecision.parse("{\"tasks\":{\"id\":\"a\"}}"));
    }

    @Test void oldSavesWithoutManagementLoadAndBoardRoundTrips(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("artificial-sovereignty.json");
        Files.writeString(file, "{\"king_1\":{\"objective\":\"legacy\"}}");
        KingdomState legacy = WorldStateStore.load(file, 0).kingdoms().get("king_1");
        assertTrue(legacy.management().tasks.isEmpty());
        tasks(legacy.management(), "[{\"id\":\"a\",\"description\":\"x\",\"requires\":{\"bread\":2}}]", 0);
        legacy.management().claim(A, template -> true);
        var kingdoms = new HashMap<String, KingdomState>();
        kingdoms.put("king_1", legacy);
        WorldStateStore.save(file, kingdoms, 1_000);
        Task loaded = WorldStateStore.load(file, 2_000).kingdoms().get("king_1").management().tasks.get("a");
        assertEquals(TaskStatus.CLAIMED, loaded.status);
        assertEquals(A, loaded.claimant);
        assertEquals(2, loaded.requires.get("minecraft:bread"));
    }
}
