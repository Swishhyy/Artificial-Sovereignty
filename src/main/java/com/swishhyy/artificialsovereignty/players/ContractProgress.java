package com.swishhyy.artificialsovereignty.players;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Which players accepted which tracked contracts and the verified progress each has made, by
 * contract ID and player UUID. A player who completed a non-repeatable contract is kept as
 * {@link #DONE} so they cannot take it again.
 */
public final class ContractProgress {
    public static final int MAX_PLAYERS_PER_CONTRACT = 32;
    public static final int MAX_CONTRACTS_PER_PLAYER = 4;
    static final int DONE = -1;

    private Map<String, Map<String, Integer>> progress = new LinkedHashMap<>();

    public void engage(String contract, String player) {
        Map<String, Integer> players = progress.computeIfAbsent(contract, unused -> new LinkedHashMap<>());
        Integer current = players.get(player);
        if (current != null && current == DONE) throw new IllegalArgumentException("You already completed contract " + contract + ".");
        if (current != null) throw new IllegalArgumentException("You already accepted contract " + contract + ".");
        if (players.size() >= MAX_PLAYERS_PER_CONTRACT) throw new IllegalArgumentException("Contract " + contract + " has enough takers.");
        if (contractsOf(player).size() >= MAX_CONTRACTS_PER_PLAYER)
            throw new IllegalArgumentException("You already hold " + MAX_CONTRACTS_PER_PLAYER + " contracts with this kingdom; finish or abandon one.");
        players.put(player, 0);
    }

    public void abandon(String contract, String player) {
        Map<String, Integer> players = progress.get(contract);
        Integer current = players == null ? null : players.get(player);
        if (current == null || current == DONE) throw new IllegalArgumentException("You have not accepted contract " + contract + ".");
        players.remove(player);
    }

    /** True while the player is working on the contract (accepted and not finished). */
    public boolean engaged(String contract, String player) {
        Map<String, Integer> players = progress.get(contract);
        Integer current = players == null ? null : players.get(player);
        return current != null && current != DONE;
    }

    public int of(String contract, String player) {
        return engaged(contract, player) ? progress.get(contract).get(player) : 0;
    }

    /** Adds verified progress, capped at what the contract needs. */
    public void add(String contract, String player, int units, int required) {
        if (engaged(contract, player)) progress.get(contract).merge(player, units, (a, b) -> Math.min(required, a + b));
    }

    /** After a reward: repeatable contracts start over, others are closed for this player. */
    public void completed(String contract, String player, boolean repeatable) {
        if (engaged(contract, player)) progress.get(contract).put(player, repeatable ? 0 : DONE);
    }

    /** Contract IDs this player is working on. */
    public List<String> contractsOf(String player) {
        List<String> held = new ArrayList<>();
        progress.forEach((contract, players) -> { if (engaged(contract, player)) held.add(contract); });
        return held;
    }

    /** Engaged players of one contract with their progress. */
    public Map<String, Integer> workers(String contract) {
        Map<String, Integer> working = new LinkedHashMap<>();
        progress.getOrDefault(contract, Map.of()).forEach((player, units) -> { if (units != DONE) working.put(player, units); });
        return working;
    }

    /** Drops progress of contracts that left the board, and of contracts posted again (their terms changed). */
    public void retain(Predicate<String> stillOpen) {
        progress.keySet().removeIf(stillOpen.negate());
    }

    public void forget(String contract) {
        progress.remove(contract);
    }

    public ContractProgress copy() {
        ContractProgress copy = new ContractProgress();
        progress.forEach((contract, players) -> copy.progress.put(contract, new LinkedHashMap<>(players)));
        return copy;
    }
}
