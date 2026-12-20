package com.swishhyy.artificialsovereignty.world.players;

import com.swishhyy.artificialsovereignty.players.Contract;
import com.swishhyy.artificialsovereignty.players.Exchange;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Contract deliveries and itemised donations a player asks for in chat. Items leave a player only
 * through that player's own command, and only together with whatever they receive in return.
 */
public final class PlayerCounter {
    private PlayerCounter() {}

    /** What to tell the player; when {@code ledgerKind} is set, items moved and the caller records it. */
    public record Outcome(String reply, String ledgerKind, String ledgerDetail, String eventCategory, String eventSummary) {
        static Outcome refused(String reply) {
            return new Outcome(reply, null, null, null, null);
        }

        public boolean completed() {
            return ledgerKind != null;
        }
    }

    /** {@code king} is the King's entity if it is loaded, within reach and willing to deal with this player, else null. */
    public static Outcome deliver(PlayerSettings settings, KingdomState kingdom, Villager king, ServerPlayer player, String contractId, long day) {
        if (!settings.allowContracts()) return Outcome.refused("Contracts are disabled on this server.");
        Contract contract = kingdom.contracts == null ? null : kingdom.contracts.open(contractId, day);
        if (contract == null) return Outcome.refused("No open contract " + contractId + ". See /kingdom info for open contracts.");
        if (contract.type().tracked())
            return Outcome.refused("Contract " + contractId + " is not a delivery: \"accept " + contractId + "\", do the work, then \"claim " + contractId + "\".");
        if (king == null) return Outcome.refused("Approach a friendly King (within 4 blocks) to deliver.");
        Exchange exchange = contract.exchange();
        try {
            List<String> missing = exchange.playerShortfall(id -> InventoryExchange.count(player.getInventory(), id));
            if (!missing.isEmpty()) return Outcome.refused("You still need " + missing + " (plain items only).");
            List<String> unpaid = exchange.kingShortfall(id -> InventoryExchange.count(king.getInventory(), id));
            if (!unpaid.isEmpty()) return Outcome.refused("The King cannot pay this reward right now; nothing was taken.");
        } catch (IllegalArgumentException unknownItem) {
            return Outcome.refused("This contract names an item this server does not have: " + unknownItem.getMessage());
        }
        if (!InventoryExchange.execute(player.getInventory(), king.getInventory(), exchange))
            return Outcome.refused("Not enough inventory space on one side; nothing was exchanged.");
        Contract completed = kingdom.contracts().complete(contractId, day);
        String name = player.getName().getString();
        return new Outcome("Contract " + contractId + " completed. Delivered " + contract.deliver() + ", received " + contract.reward() + ".",
            "contract_fulfilled", contractId + " deliver", "contract", name + " completed contract " + contractId + ": delivered "
            + contract.deliver() + ", received " + contract.reward() + "; completions " + completed.completions()
            + (completed.maxCompletions() == null ? "" : "/" + completed.maxCompletions()));
    }

    /** Moves exactly the named plain items from the player to a nearby King ({@code king} as for deliver). */
    public static Outcome donate(PlayerSettings settings, Villager king, ServerPlayer player, String arguments) {
        if (!settings.allowDonations()) return Outcome.refused("Donations are disabled on this server.");
        Exchange gift;
        try {
            gift = Exchange.donation(arguments);
            if (!gift.playerShortfall(id -> InventoryExchange.count(player.getInventory(), id)).isEmpty())
                return Outcome.refused("You do not hold that many plain " + gift.fromPlayer().keySet().iterator().next() + ".");
        } catch (IllegalArgumentException invalid) {
            return Outcome.refused(invalid.getMessage());
        }
        if (king == null) return Outcome.refused("Approach the King (within 4 blocks) to donate.");
        if (!InventoryExchange.execute(player.getInventory(), king.getInventory(), gift))
            return Outcome.refused("The King has no room for that; nothing was taken.");
        var entry = gift.fromPlayer().entrySet().iterator().next();
        String what = entry.getValue() + " " + entry.getKey();
        return new Outcome("Donated " + what + ".", "donated", what, "donation", player.getName().getString() + " donated " + what);
    }
}
