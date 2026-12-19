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
            if (contract.type() == com.swishhyy.artificialsovereignty.players.ContractKind.ESCORT
                && context.kingdom().workers.stream().noneMatch(worker -> contract.target().equals(worker.uuid)))
                throw new IllegalArgumentException("contracts: escort target " + contract.target() + " is not one of your citizens");
            if (contract.type() == com.swishhyy.artificialsovereignty.players.ContractKind.BUILD
                && !context.kingdom().construction().projects.containsKey(contract.target()))
                throw new IllegalArgumentException("contracts: build target " + contract.target() + " is not one of your existing projects; create it in an earlier decision");
        }
        KingdomState kingdom = context.kingdom();
        long day = context.day();
        int max = settings.maxContracts();
        orders.apply(kingdom.contracts == null ? new ContractBoard() : kingdom.contracts.copy(), day, max);
        return () -> {
            orders.apply(kingdom.contracts(), day, max);
            // Reposting changes the terms, so earlier progress on that ID no longer counts.
            var progress = kingdom.relations().players().contracts;
            orders.withdraw().forEach(progress::forget);
            orders.post().forEach(contract -> progress.forget(contract.id()));
        };
    }
}
