package com.swishhyy.artificialsovereignty;

import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.llm.DecisionFields;
import com.swishhyy.artificialsovereignty.players.Contract;
import com.swishhyy.artificialsovereignty.players.ContractBoard;
import com.swishhyy.artificialsovereignty.players.ContractOrders;
import com.swishhyy.artificialsovereignty.players.Exchange;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.WorldStateStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PlayerInteractionTest {
    private static final String WOOL = "{\"post\":[{\"id\":\"wool\",\"description\":\"Wool for beds\",\"deliver\":{\"white_wool\":16},"
        + "\"reward\":{\"bread\":8,\"minecraft:emerald\":1},\"expiresDay\":40,\"maxCompletions\":2}]}";

    private static ContractOrders orders(String json) {
        return ContractOrders.parse(JsonParser.parseString(json));
    }

    private static void rejects(String json) {
        assertThrows(IllegalArgumentException.class, () -> orders(json), json);
    }

    @Test void contractsFieldIsRegisteredAndCanonicalisesItems() {
        assertNotNull(DecisionFields.get("contracts"));
        Contract contract = orders(WOOL).post().getFirst();
        assertEquals(Map.of("minecraft:white_wool", 16), contract.deliver());
        assertEquals(Map.of("minecraft:bread", 8, "minecraft:emerald", 1), contract.reward());
        assertEquals(40L, contract.expiresDay());
        assertEquals(2, contract.maxCompletions());
        assertEquals(List.of("old"), orders("{\"withdraw\":[\"old\"]}").withdraw());
    }

    @Test void contractValidationRejectsMalformedOrUnboundedOrders() {
        rejects("{}");
        rejects("[]");
        rejects("{\"cancel\":[\"x\"]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"wheat\":1},\"reward\":{\"bread\":1},\"bonus\":1}]}");
        rejects("{\"post\":[{\"id\":\"Bad Id\",\"description\":\"d\",\"deliver\":{\"wheat\":1},\"reward\":{\"bread\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"" + "x".repeat(ContractOrders.MAX_DESCRIPTION + 1)
            + "\",\"deliver\":{\"wheat\":1},\"reward\":{\"bread\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{},\"reward\":{\"bread\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"wheat\":0},\"reward\":{\"bread\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"wheat\":1.5},\"reward\":{\"bread\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"wheat\":" + (ContractOrders.MAX_ITEM_COUNT + 1) + "},\"reward\":{\"bread\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"a\":1,\"b\":1,\"c\":1,\"d\":1,\"e\":1},\"reward\":{\"bread\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"wheat\":1,\"minecraft:wheat\":2},\"reward\":{\"bread\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"wheat\":1},\"reward\":{\"minecraft:wheat\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"Wheat!\":1},\"reward\":{\"bread\":1}}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"wheat\":1},\"reward\":{\"bread\":1},\"maxCompletions\":0}]}");
        rejects("{\"post\":[{\"id\":\"a\",\"description\":\"d\",\"deliver\":{\"wheat\":1},\"reward\":{\"bread\":1}}],\"withdraw\":[\"a\"]}");
        rejects("{\"withdraw\":[\"a\",\"a\"]}");
        rejects("{\"withdraw\":[" + "\"a\",".repeat(ContractOrders.MAX_ORDERS) + "\"z\"]}");
    }

    @Test void ordersApplyToACopyWithoutTouchingTheBoard() {
        var board = new ContractBoard();
        orders(WOOL).apply(board, 10, 8);
        var draft = board.copy();
        orders("{\"withdraw\":[\"wool\"]}").apply(draft, 11, 8);
        assertNull(draft.open("wool", 11));
        assertNotNull(board.open("wool", 11));
        assertThrows(IllegalArgumentException.class, () -> orders("{\"withdraw\":[\"missing\"]}").apply(board.copy(), 11, 8));
        assertThrows(IllegalArgumentException.class, () -> orders(WOOL).apply(new ContractBoard(), 40, 8), "expiry must be in the future");
    }

    @Test void boardEnforcesTheServerCapButAllowsReplacement() {
        var board = new ContractBoard();
        orders(WOOL).apply(board, 1, 1);
        board.complete("wool", 2);
        orders(WOOL).apply(board, 3, 1);
        assertEquals(0, board.open("wool", 3).completions(), "replacing restarts the count");
        String other = WOOL.replace("\"id\":\"wool\"", "\"id\":\"other\"");
        assertThrows(IllegalArgumentException.class, () -> orders(other).apply(board, 3, 1));
        assertThrows(IllegalArgumentException.class, () -> orders(other).apply(new ContractBoard(), 3, 0));
    }

    @Test void completionsAreCountedAndCloseTheContractAtItsLimit() {
        var board = new ContractBoard();
        orders(WOOL).apply(board, 5, 8);
        assertEquals(1, board.complete("wool", 6).completions());
        assertEquals(1, board.open("wool", 6).completions());
        Contract last = board.complete("wool", 7);
        assertEquals(2, last.completions());
        assertTrue(last.exhausted());
        assertNull(board.open("wool", 7));
        assertThrows(IllegalArgumentException.class, () -> board.complete("wool", 7));
    }

    @Test void expiredContractsCannotBeCompletedAndLeaveOnTheNextPost() {
        var board = new ContractBoard();
        orders(WOOL).apply(board, 5, 1);
        assertNotNull(board.open("wool", 39));
        assertNull(board.open("wool", 40));
        assertThrows(IllegalArgumentException.class, () -> board.complete("wool", 40));
        assertEquals("", board.summary(40));
        orders(WOOL.replace("\"id\":\"wool\"", "\"id\":\"next\"").replace("40", "90")).apply(board, 41, 1);
        assertEquals(1, board.open(41).size());
    }

    @Test void exchangePlanningReportsWhatEachSideLacks() {
        var exchange = new Exchange(Map.of("minecraft:white_wool", 16), Map.of("minecraft:bread", 8, "minecraft:emerald", 1));
        Map<String, Integer> player = Map.of("minecraft:white_wool", 10);
        Map<String, Integer> king = Map.of("minecraft:bread", 8);
        assertEquals(List.of("6 minecraft:white_wool"), exchange.playerShortfall(item -> player.getOrDefault(item, 0)));
        assertEquals(List.of("1 minecraft:emerald"), exchange.kingShortfall(item -> king.getOrDefault(item, 0)));
        assertTrue(exchange.playerShortfall(item -> 64).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new Exchange(Map.of(), Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new Exchange(Map.of("minecraft:bread", 1), Map.of("minecraft:bread", 2)));
        assertThrows(IllegalArgumentException.class, () -> new Exchange(Map.of("minecraft:bread", -1), Map.of()));
    }

    @Test void donationsParseOnlyAnItemAndABoundedCount() {
        assertEquals(Map.of("minecraft:oak_log", 32), Exchange.donation("OAK_LOG 32").fromPlayer());
        assertTrue(Exchange.donation("bread 1").fromKing().isEmpty());
        for (String bad : List.of("", "bread", "bread 0", "bread -1", "bread 2x", "bread 1 2", "bread " + (Exchange.MAX_DONATION + 1), "bread! 1"))
            assertThrows(IllegalArgumentException.class, () -> Exchange.donation(bad), bad);
    }

    @Test void settingsDefaultToEnabledAndValidateTheCap(@TempDir Path directory) throws Exception {
        var settings = PlayerSettings.defaults();
        assertTrue(settings.allowTrading() && settings.allowContracts() && settings.allowDonations());
        assertEquals(PlayerSettings.DEFAULT_MAX_CONTRACTS, settings.maxContracts());
        Files.createDirectories(directory.resolve(PlayerSettings.FILE_NAME).getParent());
        Files.writeString(directory.resolve(PlayerSettings.FILE_NAME), "{\"allowContracts\":false}");
        var partial = PlayerSettings.load(directory);
        assertFalse(partial.allowContracts());
        assertTrue(partial.allowTrading(), "missing switches stay enabled");
        Files.createDirectories(directory.resolve(PlayerSettings.FILE_NAME).getParent());
        Files.writeString(directory.resolve(PlayerSettings.FILE_NAME), "{\"maxContracts\":" + (PlayerSettings.LIMIT_MAX_CONTRACTS + 1) + "}");
        assertThrows(IllegalStateException.class, () -> PlayerSettings.load(directory));
    }

    @Test void contractsSurviveSaveAndOldSavesLoadWithout(@TempDir Path directory) throws Exception {
        var kingdom = new KingdomState();
        assertNull(kingdom.contracts);
        orders(WOOL).apply(kingdom.contracts(), 1, 8);
        kingdom.contracts().complete("wool", 2);
        Path file = directory.resolve("state.json");
        WorldStateStore.save(file, Map.of("king_1", kingdom), 0);
        var loaded = WorldStateStore.load(file, 1).kingdoms().get("king_1").contracts().open("wool", 3);
        assertEquals(1, loaded.completions());
        assertEquals(Map.of("minecraft:bread", 8, "minecraft:emerald", 1), loaded.reward());
        assertEquals(2, loaded.maxCompletions());
    }
}
