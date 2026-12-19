package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.governance.Visit;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;

/** Concrete player membership, opt-in tax and event-based local law enforcement. */
final class PlayerPolicies {
    private final SovereigntyGame game;
    PlayerPolicies(SovereigntyGame game) { this.game = game; }

    /** Player-initiated membership/payment messages, no model call or hidden item removal. */
    boolean handlePlayerPolicy(ServerPlayer player, String id, String text) {
        KingdomState state = game.kingdom(id);
        if (state == null || state.collapsed) return false;
        String name = player.getName().getString();
        MinecraftServer server = player.level().getServer();
        if (game.configuration().kings().stream().noneMatch(k -> k.enabled() && k.id().equals(id))) return false;
        if (text.equalsIgnoreCase("laws") || text.equalsIgnoreCase("status")) {
            player.sendSystemMessage(Component.literal(game.laws(state) + "\nMembership: "
                + state.members.getOrDefault(name, "visitor") + ", stance: "
                + state.government.relationships.getOrDefault("player:" + name, "neutral")));
            return true;
        }
        if (text.equalsIgnoreCase("offers")) {
            player.sendSystemMessage(Component.literal(id + " offers " + state.offers));
            return true;
        }
        if (text.startsWith("trade ")) {
            String key = text.substring(6).trim();
            Barter offer = state.offers.get(key);
            Villager seller = game.kingEntity(server, state);
            if (offer == null || seller == null || seller.level() != player.level()
                || player.distanceToSqr(seller) > 16 || player.isSpectator()
                || state.government.hostileTo("player:" + name)) {
                player.sendSystemMessage(Component.literal("Check the offer ID and approach a friendly King."));
            } else if (offer.exchange(seller.getInventory(), player.getInventory())) {
                game.appendEvent(server, id, "trade", name + " accepted " + key);
                player.sendSystemMessage(Component.literal("Trade completed. Received " + offer.quantity() + " " + offer.give()));
                game.save();
            } else player.sendSystemMessage(Component.literal("Trade failed. Check stock and inventory space."));
            return true;
        }
        if (text.equalsIgnoreCase("leave")) {
            state.members.remove(name);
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
            if (game.configuration().world().membershipMode().equals("allow") || "invited".equals(state.members.get(name))) {
                if (state.members.size() >= 128 && !state.members.containsKey(name)) return true;
                state.members.put(name, "member");
                game.appendEvent(server, id, "membership", name + " joined.");
                player.sendSystemMessage(Component.literal("You joined " + id + "."));
                game.save();
                return true;
            }
            // In invitation mode, the King considers the player's request normally.
            return false;
        }
        if (text.equalsIgnoreCase("pay tax")) {
            Villager king = game.kingEntity(server, state);
            int tax = state.government.taxBread;
            if (!"member".equals(state.members.get(name)) || king == null || king.level() != player.level()
                || player.distanceToSqr(king) > 16 || tax <= 0) {
                player.sendSystemMessage(Component.literal("No payable tax here. Be a member and approach the King."));
                return true;
            }
            long day = king.level().getGameTime() / 24000L;
            if (state.taxPaidDay.getOrDefault(name, -1L) == day) {
                player.sendSystemMessage(Component.literal("Tax already paid today."));
                return true;
            }
            if (!PhysicalInventory.transfer(player.getInventory(), king.getInventory(), Items.BREAD, tax)) {
                player.sendSystemMessage(Component.literal("Tax is " + tax + " bread; insufficient bread or King inventory full."));
                return true;
            }
            state.taxPaidDay.put(name, day);
            game.appendEvent(server, id, "tax", name + " voluntarily paid " + tax + " bread.");
            player.sendSystemMessage(Component.literal("Paid " + tax + " bread to " + id + "."));
            game.save();
            return true;
        }
        return false;
    }

    private static boolean weapon(ItemStack stack) {
        if (stack.isEmpty()) return false;
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.endsWith("_sword") || path.endsWith("_axe") || path.endsWith("_spear")
            || path.equals("bow") || path.equals("crossbow") || path.equals("trident") || path.equals("mace");
    }

    void observe(MinecraftServer server, String id, KingdomState state, ServerPlayer player, Visit visit) {
        if (state.government.enforcement.isEmpty()) return;
        long tick = server.getTickCount();
        if (visit.started("armed", weapon(player.getMainHandItem()) || weapon(player.getOffhandItem()), tick))
            enforceLaw(server, id, state, player, "armed");
        if (visit.started("sprint", player.isSprinting(), tick))
            enforceLaw(server, id, state, player, "sprint");
        if (visit.started("blocking", player.isBlocking(), tick))
            enforceLaw(server, id, state, player, "blocking");
    }

    void enforceLaw(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String event) {
        for (var entry : state.government.enforcement.entrySet()) {
            var rule = entry.getValue();
            String member = state.members.get(player.getName().getString());
            if (!rule.event().equals(event) || (rule.membersExempt() && "member".equals(member))) continue;
            String law = state.government.laws.get(entry.getKey());
            if (law == null) continue;
            if (!rule.response().equals("report")) player.sendSystemMessage(Component.literal("[" + id + "] Law: " + law));
            if (rule.response().equals("hostile") && game.configuration().rules().allowPlayerHostility()) {
                try { state.government.setRelationship("player:" + player.getName().getString(), "hostile"); }
                catch (IllegalArgumentException ignored) { }
            }
            state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
            game.appendEvent(server, id, "law_event", player.getName().getString() + " triggered " + entry.getKey());
        }
    }

}
