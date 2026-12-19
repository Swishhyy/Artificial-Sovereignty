package com.swishhyy.artificialsovereignty.world;

import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.config.SettingsFile;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.Treaty;
import com.swishhyy.artificialsovereignty.governance.Visit;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.players.PlayerCounter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;

/** Concrete player membership, opt-in tax, donations, fines and event-based local law enforcement. */
final class PlayerPolicies {
    /** Players pay, trade and donate in person: within four blocks of the King. */
    private static final double NEAR_KING_DISTANCE_SQR = 16;
    /** A server that allows forced fines still needs the King close enough to collect them. */
    private static final double FORCED_FINE_DISTANCE_SQR = 256;
    private final SovereigntyGame game;
    private GovernanceSettings settings;
    PlayerPolicies(SovereigntyGame game) { this.game = game; }

    private GovernanceSettings settings() {
        if (settings == null) {
            try {
                settings = SettingsFile.load(game.configDirectory(), GovernanceSettings.FILE, GovernanceSettings.class, GovernanceSettings::defaults);
            } catch (IllegalStateException exception) {
                ArtificialSovereignty.LOGGER.error("Invalid governance settings; forced fines stay disabled until the file is fixed and the server restarts.", exception);
                settings = GovernanceSettings.defaults();
            }
        }
        return settings;
    }

    private static long day(MinecraftServer server) {
        return server.overworld().getGameTime() / 24000L;
    }

    /** Appends an observed fact to the kingdom's reputation ledger for this player. */
    void note(MinecraftServer server, KingdomState state, ServerPlayer player, String kind, String detail) {
        state.civic().reputation.record(player.getUUID().toString(), player.getName().getString(), day(server), kind, detail);
    }

    /** Ends due treaties once per day and reports them to the kingdom. */
    void dailyRecords(MinecraftServer server, String id, KingdomState state) {
        settings(); // create governance.json at startup so administrators can find the opt-in
        for (Treaty treaty : state.civic().treaties.expire(day(server)))
            game.appendEvent(server, id, "treaty_expired", treaty.toString());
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
        if (text.startsWith("trade ") && !PlayerSettings.active().allowTrading()) {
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
            if (state.members.remove(name) != null) note(server, state, player, "left_kingdom", "");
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
                note(server, state, player, "joined", "");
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
            if (!"member".equals(state.members.get(name)) || !nearKing(player, king, NEAR_KING_DISTANCE_SQR) || tax <= 0) {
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
            note(server, state, player, "paid_tax", tax + " bread");
            game.appendEvent(server, id, "tax", name + " voluntarily paid " + tax + " bread.");
            player.sendSystemMessage(Component.literal("Paid " + tax + " bread to " + id + "."));
            game.save();
            return true;
        }
        if (text.equalsIgnoreCase("pay fine")) {
            int owed = state.civic().justice.fineOwed(uuid);
            if (owed == 0) player.sendSystemMessage(Component.literal("You owe no fine to " + id + "."));
            else if (!collectFine(server, id, state, player, NEAR_KING_DISTANCE_SQR, "voluntary"))
                player.sendSystemMessage(Component.literal("Your fine is " + owed + " bread. Approach the King with enough bread; the King needs room for it."));
            return true;
        }
        if (text.equalsIgnoreCase("donate")) {
            if (PlayerSettings.active().allowDonations()) donate(server, id, state, player);
            else player.sendSystemMessage(Component.literal("Donations are disabled on this server."));
            return true;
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
                ? PlayerCounter.deliver(state, reachable && !state.government.hostileToPlayer(name, uuid) ? king : null, player, text.substring(8).trim(), day(server))
                : PlayerCounter.donate(reachable ? king : null, player, text.substring(7));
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

    /** Gives the whole held stack to the King; only plain (component-free) items move. */
    private void donate(MinecraftServer server, String id, KingdomState state, ServerPlayer player) {
        Villager king = game.kingEntity(server, state);
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || !nearKing(player, king, NEAR_KING_DISTANCE_SQR)) {
            player.sendSystemMessage(Component.literal("Hold what you want to donate and approach the King."));
            return;
        }
        // The transfer takes plain items of this type from anywhere, so only a plain held stack is unambiguous.
        if (!ItemStack.isSameItemSameComponents(held, new ItemStack(held.getItem()))) {
            player.sendSystemMessage(Component.literal("Only plain items (no enchantments, names or damage) can be donated."));
            return;
        }
        int count = held.getCount();
        String item = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
        if (!PhysicalInventory.transfer(player.getInventory(), king.getInventory(), held.getItem(), count)) {
            player.sendSystemMessage(Component.literal("Donation failed: only plain items can be given and the King needs room."));
            return;
        }
        note(server, state, player, "donated", count + " " + item);
        game.appendEvent(server, id, "donation", player.getName().getString() + " donated " + count + " " + item);
        player.sendSystemMessage(Component.literal("Donated " + count + " " + item + " to " + id + "."));
        game.save();
    }

    /** Moves the whole owed fine in bread from the player to a nearby King, or nothing. */
    private boolean collectFine(MinecraftServer server, String id, KingdomState state, ServerPlayer player, double distanceSqr, String manner) {
        String uuid = player.getUUID().toString();
        Justice justice = state.civic().justice;
        int owed = justice.fineOwed(uuid);
        Villager king = game.kingEntity(server, state);
        if (owed <= 0 || !nearKing(player, king, distanceSqr)
            || !PhysicalInventory.transfer(player.getInventory(), king.getInventory(), Items.BREAD, owed)) return false;
        justice.settleFine(uuid);
        note(server, state, player, "fine_paid", owed + " bread " + manner);
        game.appendEvent(server, id, "fine", player.getName().getString() + " paid a fine of " + owed + " bread (" + manner + ")");
        player.sendSystemMessage(Component.literal("Paid a fine of " + owed + " bread to " + id + "."));
        game.save();
        return true;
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
                // A UUID entry, once the King has set one, decides the stance; otherwise use the name, as the King does,
                // so a later peace "player:Name" from the King is not shadowed by an entry it never wrote.
                String byUuid = "player:" + player.getUUID();
                String subject = state.government.relationships.containsKey(byUuid) ? byUuid : "player:" + player.getName().getString();
                try { state.government.setRelationship(subject, "hostile"); }
                catch (IllegalArgumentException ignored) { }
            }
            punish(server, id, state, player, entry.getKey(), rule);
            state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + 40);
            game.appendEvent(server, id, "law_event", player.getName().getString() + " triggered " + entry.getKey());
        }
    }

    /** Records the offense and applies the fine or wanted response; neither grants new attack rights. */
    private void punish(MinecraftServer server, String id, KingdomState state, ServerPlayer player,
                        String lawId, Government.Enforcement rule) {
        String uuid = player.getUUID().toString();
        long day = day(server);
        Justice justice = state.civic().justice;
        justice.record(uuid, player.getName().getString(), new Justice.Offense(day, lawId, rule.event(), rule.effectiveSeverity(), rule.response()));
        note(server, state, player, "law_violation", lawId);
        if (rule.response().equals("wanted")) {
            justice.declareWanted(uuid, day + rule.wantedDays());
            player.sendSystemMessage(Component.literal("[" + id + "] You are wanted until day " + justice.get(uuid).wantedUntilDay + "."));
        } else if (rule.response().equals("fine")) {
            justice.demandFine(uuid, rule.fineBread());
            if (settings().allowForcedFines() && collectFine(server, id, state, player, FORCED_FINE_DISTANCE_SQR, "collected")) return;
            player.sendSystemMessage(Component.literal("[" + id + "] Fine: " + rule.fineBread() + " bread for " + lawId
                + " (owed in total: " + justice.fineOwed(uuid) + "). Pay with \"@" + id + " pay fine\" near the King."));
        }
    }

}
