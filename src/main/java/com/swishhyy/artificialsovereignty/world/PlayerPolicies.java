package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.Visit;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.players.PlayerCounter;
import com.swishhyy.artificialsovereignty.world.governance.Payments;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;

/** Concrete player membership, trade, donations and fines; civic commands and law enforcement are delegated to the civic authority. */
final class PlayerPolicies {
    /** Players pay, trade and donate in person: within four blocks of the King. */
    private static final double NEAR_KING_DISTANCE_SQR = Payments.NEAR_KING_DISTANCE_SQR;
    private static final String MEMBER = "member";
    private static final String DENIED = "denied";
    private final SovereigntyGame game;
    PlayerPolicies(SovereigntyGame game) { this.game = game; }

    private static long day(MinecraftServer server) {
        return server.overworld().getGameTime() / 24000L;
    }

    /** Appends an observed fact to the kingdom's reputation ledger for this player. */
    void note(MinecraftServer server, KingdomState state, ServerPlayer player, String kind, String detail) {
        state.civic().reputation.record(player.getUUID().toString(), player.getName().getString(), day(server), kind, detail);
    }

    /** Ends due treaties, laws, sentences and bounties, and runs the daily civic sweep. */
    void dailyRecords(MinecraftServer server, String id, KingdomState state) {
        game.civic().daily(server, id, state);
    }

    private static boolean nearKing(ServerPlayer player, Villager king, double distanceSqr) {
        return king != null && king.level() == player.level() && player.distanceToSqr(king) <= distanceSqr;
    }

    /** Player-initiated membership/payment messages, no model call or hidden item removal. */
    boolean handlePlayerPolicy(ServerPlayer player, String id, String text) {
        KingdomState state = game.kingdom(id);
        if (state == null || state.collapsed) return false;
        String name = player.getName().getString();
        String uuid = player.getUUID().toString();
        MinecraftServer server = player.level().getServer();
        if (game.configuration().kings().stream().noneMatch(k -> k.enabled() && k.id().equals(id))) return false;
        if (game.civic().command(player, id, state, text)) return true;
        if (text.equalsIgnoreCase("laws") || text.equalsIgnoreCase("status")) {
            Justice justice = state.civic().justice;
            player.sendSystemMessage(Component.literal(game.laws(state) + "\nMembership: "
                + state.members.getOrDefault(name, "visitor") + ", stance: " + state.government.playerStance(name, uuid)
                + (justice.wanted(uuid, day(server)) ? ", wanted until day " + justice.get(uuid).wantedUntilDay : "")
                + (justice.fineOwed(uuid) > 0 ? ", fine owed: " + justice.fineOwed(uuid) + " bread" : "")));
            return true;
        }
        if (text.equalsIgnoreCase("offers")) {
            player.sendSystemMessage(Component.literal(id + " offers " + state.offers));
            return true;
        }
        if (text.startsWith("trade ") && !PlayerSettings.forKing(id).allowTrading()) {
            player.sendSystemMessage(Component.literal("Player trading is disabled on this server."));
            return true;
        }
        if (text.startsWith("trade ")) {
            String key = text.substring(6).trim();
            Barter offer = state.offers.get(key);
            Villager seller = game.kingEntity(server, state);
            if (offer == null || !nearKing(player, seller, NEAR_KING_DISTANCE_SQR) || player.isSpectator()
                || state.government.hostileToPlayer(name, uuid)) {
                player.sendSystemMessage(Component.literal("Check the offer ID and approach a friendly King."));
            } else if (state.economy().embargoesPlayer(name, uuid)) {
                player.sendSystemMessage(Component.literal(id + " has placed you under embargo and refuses to trade."));
            } else if (offer.exchange(seller.getInventory(), player.getInventory())) {
                com.swishhyy.artificialsovereignty.world.logistics.TradeLog.playerAccepted(server, state, id, name, key,
                    offer.give(), offer.quantity(), offer.receive(), offer.price());
                note(server, state, player, "traded", key);
                player.sendSystemMessage(Component.literal("Trade completed. Received " + offer.quantity() + " " + offer.give()));
                game.save();
            } else player.sendSystemMessage(Component.literal("Trade failed. Check stock and inventory space."));
            return true;
        }
        if (text.equalsIgnoreCase("leave")) {
            // Only a membership can be left; a King's denial or invitation is not the player's to erase.
            if (!state.members.remove(name, MEMBER)) {
                player.sendSystemMessage(Component.literal("You are not a member of " + id + "."));
                return true;
            }
            note(server, state, player, "left_kingdom", "");
            game.appendEvent(server, id, "membership", name + " left the kingdom.");
            player.sendSystemMessage(Component.literal("You left " + id + "."));
            game.save();
            return true;
        }
        if (text.equalsIgnoreCase("join")) {
            if (!game.configuration().rules().allowPlayerJoining() || game.configuration().world().membershipMode().equals("deny")) {
                player.sendSystemMessage(Component.literal("Player membership is disabled."));
                return true;
            }
            String status = state.members.get(name);
            if (DENIED.equals(status)) {
                player.sendSystemMessage(Component.literal(id + " has refused your membership."));
                return true;
            }
            if (MEMBER.equals(status)) {
                player.sendSystemMessage(Component.literal("You are already a member of " + id + "."));
                return true;
            }
            if (game.configuration().world().membershipMode().equals("allow") || "invited".equals(status)) {
                if (state.members.size() >= 128 && !state.members.containsKey(name)) return true;
                state.members.put(name, MEMBER);
                note(server, state, player, "joined", "");
                game.appendEvent(server, id, "membership", name + " joined.");
                player.sendSystemMessage(Component.literal("You joined " + id + "."));
                game.save();
                return true;
            }
            // In invitation mode, the King considers the player's request normally.
            return false;
        }
        if (text.equalsIgnoreCase("pay fine")) {
            int owed = state.civic().justice.fineOwed(uuid);
            if (owed == 0) player.sendSystemMessage(Component.literal("You owe no fine to " + id + "."));
            else if (!game.civic().payments().collectFine(server, id, state, player, NEAR_KING_DISTANCE_SQR, "voluntary"))
                player.sendSystemMessage(Component.literal("Your fine is " + owed + " bread. Approach the King with enough bread; the King needs room for it."));
            return true;
        }
        if (text.equalsIgnoreCase("donate")) {
            // A bare "donate" gives the held stack through the same itemised donation rules.
            ItemStack held = player.getMainHandItem();
            if (held.isEmpty()) {
                player.sendSystemMessage(Component.literal("Hold what you want to donate, or use: @" + id + " donate <item> <count>."));
                return true;
            }
            // The transfer takes plain items of this type from anywhere, so only a plain held stack is unambiguous.
            if (!ItemStack.isSameItemSameComponents(held, new ItemStack(held.getItem()))) {
                player.sendSystemMessage(Component.literal("Only plain items (no enchantments, names or damage) can be donated."));
                return true;
            }
            text = "donate " + BuiltInRegistries.ITEM.getKey(held.getItem()) + " " + held.getCount();
        }
        if (text.equalsIgnoreCase("deliver")) {
            player.sendSystemMessage(Component.literal("Use: @" + id + " deliver <contract>. See /kingdom info " + id + "."));
            return true;
        }
        if (text.startsWith("deliver ") || text.startsWith("donate ")) {
            Villager king = game.kingEntity(server, state);
            boolean reachable = nearKing(player, king, NEAR_KING_DISTANCE_SQR) && !player.isSpectator();
            boolean deliver = text.startsWith("deliver ");
            PlayerCounter.Outcome outcome = deliver
                ? PlayerCounter.deliver(PlayerSettings.forKing(id), state, reachable && !state.government.hostileToPlayer(name, uuid) ? king : null, player, text.substring(8).trim(), day(server))
                : PlayerCounter.donate(PlayerSettings.forKing(id), reachable ? king : null, player, text.substring(7));
            player.sendSystemMessage(Component.literal(outcome.reply()));
            if (outcome.completed()) {
                note(server, state, player, outcome.ledgerKind(), outcome.ledgerDetail());
                game.appendEvent(server, id, outcome.eventCategory(), outcome.eventSummary());
                game.save();
            }
            return true;
        }
        return false;
    }

    void observe(MinecraftServer server, String id, KingdomState state, ServerPlayer player, Visit visit) {
        game.civic().observe(server, id, state, player, visit);
    }

    void enforceLaw(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String event) {
        game.civic().enforce(server, id, state, player, event, null);
    }
}
