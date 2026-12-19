package com.swishhyy.artificialsovereignty.players;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A kingdom's posted contracts. Expired and fully completed contracts leave the board. */
public final class ContractBoard {
    private Map<String, Contract> contracts = new LinkedHashMap<>();

    public ContractBoard copy() {
        ContractBoard copy = new ContractBoard();
        copy.contracts = new LinkedHashMap<>(contracts);
        return copy;
    }

    /** The contract if it can be completed on this day, else null. */
    public Contract open(String id, long day) {
        Contract contract = contracts.get(id);
        return contract != null && contract.open(day) ? contract : null;
    }

    public List<Contract> open(long day) {
        return contracts.values().stream().filter(contract -> contract.open(day)).toList();
    }

    /** Posts or replaces a contract; replacing restarts its completion count. */
    public void post(Contract contract, long day, int maxContracts) {
        if (contract.expiresDay() != null && contract.expiresDay() <= day)
            throw new IllegalArgumentException("Contract " + contract.id() + " expiresDay must be after day " + day);
        removeExpired(day);
        if (!contracts.containsKey(contract.id()) && contracts.size() >= maxContracts)
            throw new IllegalArgumentException("At most " + maxContracts + " open contracts on this server; withdraw one first");
        contracts.put(contract.id(), contract);
    }

    public void withdraw(String id) {
        if (contracts.remove(id) == null) throw new IllegalArgumentException("No contract " + id + " to withdraw");
    }

    /** Counts one completion and returns the updated contract; a contract at its limit is removed. */
    public Contract complete(String id, long day) {
        Contract contract = open(id, day);
        if (contract == null) throw new IllegalArgumentException("Contract " + id + " is not open");
        Contract completed = contract.completedOnce();
        if (completed.exhausted()) contracts.remove(id);
        else contracts.put(id, completed);
        return completed;
    }

    public String summary(long day) {
        StringBuilder text = new StringBuilder();
        for (Contract contract : open(day)) text.append(contract).append(" | ");
        return text.toString();
    }

    private void removeExpired(long day) {
        contracts.values().removeIf(contract -> !contract.open(day));
    }
}
