package com.swishhyy.artificialsovereignty.world.players;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.players.Contract;
import com.swishhyy.artificialsovereignty.players.ContractBoard;
import com.swishhyy.artificialsovereignty.players.ContractOrders;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;

/** Checks contract items against the live registry and the server cap on a copy of the board, then applies. */
public final class ContractsHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        PlayerSettings settings = PlayerSettings.forKing(context.kingId());
        if (!settings.allowContracts()) throw new IllegalArgumentException("Contracts are disabled on this server; omit the contracts field");
        ContractOrders orders = ContractOrders.parse(value);
        for (Contract contract : orders.post()) {
            contract.deliver().keySet().forEach(InventoryExchange::item);
            contract.reward().keySet().forEach(InventoryExchange::item);
        }
        KingdomState kingdom = context.kingdom();
        long day = context.day();
        int max = settings.maxContracts();
        orders.apply(kingdom.contracts == null ? new ContractBoard() : kingdom.contracts.copy(), day, max);
        return () -> orders.apply(kingdom.contracts(), day, max);
    }
}
