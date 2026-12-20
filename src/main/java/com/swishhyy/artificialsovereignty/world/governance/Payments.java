package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.governance.Bounties;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Every civic payment moves real, plain items between a player's inventory and the King's, in person:
 * fines, restitution, member tax with arrears, membership fees and bounty rewards. All-or-nothing per item.
 */
public final class Payments {
    /** Players pay and are paid in person: within four blocks of the King. */
    public static final double NEAR_KING_DISTANCE_SQR = 16;
    private final CivicWorld world;

    Payments(CivicWorld world) {
        this.world = world;
    }

    /** Appends an observed fact to the kingdom's reputation ledger for this player. */
    public static void note(MinecraftServer server, KingdomState state, ServerPlayer player, String kind, String detail) {
        state.civic().reputation.record(player.getUUID().toString(), player.getName().getString(), CivicWorld.day(server), kind, detail);
    }

    /** The registered item, or null when the ID names nothing on this server (King-chosen IDs are only format-checked). */
    static Item knownItem(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(GatheringSupport.id(id));
        return item == null || item == Items.AIR ? null : item;
    }

    static boolean nearKing(ServerPlayer player, Villager king, double distanceSqr) {
        return king != null && king.level() == player.level() && player.distanceToSqr(king) <= distanceSqr && !player.isSpectator();
    }

    /** Moves the whole owed fine in bread from the player to a nearby King, or nothing. */
    public boolean collectFine(MinecraftServer server, String id, KingdomState state, ServerPlayer player, double distanceSqr, String manner) {
        String uuid = player.getUUID().toString();
        Justice justice = state.civic().justice;
        int owed = justice.fineOwed(uuid);
        Villager king = world.king(server, state);
        if (owed <= 0 || !nearKing(player, king, distanceSqr)
            || !PhysicalInventory.transfer(player.getInventory(), king.getInventory(), Items.BREAD, owed)) return false;
        justice.settleFine(uuid);
        note(server, state, player, "fine_paid", owed + " bread " + manner);
        world.event(server, id, "fine", player.getName().getString() + " paid a fine of " + owed + " bread (" + manner + ")");
        player.sendSystemMessage(Component.literal("Paid a fine of " + owed + " bread to " + id + "."));
        world.save();
        return true;
    }

    /** Pays each owed restitution item the player carries in full; returns the reply. */
    String payRestitution(MinecraftServer server, String id, KingdomState state, ServerPlayer player) {
        String uuid = player.getUUID().toString();
        Map<String, Integer> owed = Map.copyOf(state.civic().justice.restitutionOwed(uuid));
        if (owed.isEmpty()) return "You owe no restitution to " + id + ".";
        Villager king = world.king(server, state);
        if (!nearKing(player, king, NEAR_KING_DISTANCE_SQR)) return "Approach the King to pay restitution: " + owed + ".";
        List<String> paid = new ArrayList<>();
        for (var entry : owed.entrySet()) {
            Item item = knownItem(entry.getKey());
            if (item == null || !PhysicalInventory.transfer(player.getInventory(), king.getInventory(), item, entry.getValue())) continue;
            state.civic().justice.settleRestitution(uuid, entry.getKey());
            paid.add(entry.getValue() + " " + entry.getKey());
        }
        if (paid.isEmpty()) return "Restitution owed: " + owed + ". Carry the full amount of an item (plain stacks); the King needs room.";
        note(server, state, player, "restitution_paid", String.join(", ", paid));
        world.event(server, id, "restitution", player.getName().getString() + " paid restitution: " + String.join(", ", paid));
        world.save();
        Map<String, Integer> remaining = state.civic().justice.restitutionOwed(uuid);
        return "Paid restitution: " + String.join(", ", paid) + (remaining.isEmpty() ? "." : ". Still owed: " + remaining);
    }

    /** Today's member tax plus any arrears, in the polity's tax item; returns the reply. */
    String payTax(MinecraftServer server, String id, KingdomState state, ServerPlayer player) {
        String name = player.getName().getString();
        Villager king = world.king(server, state);
        int tax = state.government.taxBread;
        if (!"member".equals(state.members.get(name)) || !nearKing(player, king, NEAR_KING_DISTANCE_SQR) || tax <= 0)
            return "No payable tax here. Be a member and approach the King.";
        long day = CivicWorld.day(server);
        int arrears = state.civic().taxes.arrears(name);
        if (state.taxPaidDay.getOrDefault(name, -1L) == day && arrears == 0) return "Tax already paid today.";
        String itemId = state.government.polity().taxItemId();
        int amount = tax * (1 + arrears);
        Item taxItem = knownItem(itemId);
        if (taxItem == null) return "The tax item " + itemId + " does not exist on this server; the King must choose another.";
        if (!PhysicalInventory.transfer(player.getInventory(), king.getInventory(), taxItem, amount))
            return "Tax is " + amount + " " + itemId + (arrears > 0 ? " (including " + arrears + " days of arrears)" : "")
                + "; carry enough plain items and make sure the King has room.";
        state.taxPaidDay.put(name, day);
        state.civic().taxes.settle(name);
        note(server, state, player, "paid_tax", amount + " " + itemId);
        world.event(server, id, "tax", name + " voluntarily paid " + amount + " " + itemId + ".");
        world.save();
        return "Paid " + amount + " " + itemId + " to " + id + ".";
    }

    /** Takes a membership fee in person; true when paid or none is required. */
    boolean payFee(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String item, int count) {
        if (item == null || count == 0) return true;
        Villager king = world.king(server, state);
        Item fee = knownItem(item);
        if (fee == null || !nearKing(player, king, NEAR_KING_DISTANCE_SQR)
            || !PhysicalInventory.transfer(player.getInventory(), king.getInventory(), fee, count)) return false;
        world.event(server, id, "membership_fee", player.getName().getString() + " paid a membership fee of " + count + " " + item);
        return true;
    }

    /** Pays every bounty this player earned from the King's own inventory; returns the reply. */
    String claimBounties(MinecraftServer server, String id, KingdomState state, ServerPlayer player) {
        String uuid = player.getUUID().toString();
        Bounties bounties = state.civic().bounties;
        List<String> earned = bounties.earnedBy(uuid);
        if (earned.isEmpty()) return "You have earned no bounty from " + id + ".";
        Villager king = world.king(server, state);
        if (!nearKing(player, king, NEAR_KING_DISTANCE_SQR)) return "Approach the King to collect your bounty.";
        List<String> paid = new ArrayList<>();
        for (String target : earned) {
            Bounties.Bounty bounty = bounties.get(target);
            Item reward = knownItem(bounty.item);
            if (reward == null || !PhysicalInventory.transfer(king.getInventory(), player.getInventory(), reward, bounty.count)) continue;
            bounties.settle(target);
            paid.add(bounty.count + " " + bounty.item + " for " + bounty.targetName);
        }
        if (paid.isEmpty()) return "The King cannot pay yet: it lacks the reward items or you lack room.";
        note(server, state, player, "bounty_claimed", String.join(", ", paid));
        world.event(server, id, "bounty", player.getName().getString() + " was paid " + String.join(", ", paid));
        state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
        world.save();
        return "Paid " + String.join(", ", paid) + ".";
    }
}
