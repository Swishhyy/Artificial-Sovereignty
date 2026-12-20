package com.swishhyy.artificialsovereignty.world.players;

import com.swishhyy.artificialsovereignty.players.Agreements;
import com.swishhyy.artificialsovereignty.players.ChatRequest;
import com.swishhyy.artificialsovereignty.players.Conversations;
import com.swishhyy.artificialsovereignty.players.Exchange;
import com.swishhyy.artificialsovereignty.players.Petition;
import com.swishhyy.artificialsovereignty.players.PlayerRelations;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import com.swishhyy.artificialsovereignty.entity.Citizen;

/**
 * Structured "@king ..." requests: petitions, settlement in person, tracked contracts and the
 * player's own records, plus the administrator's gate on free speech to the King's provider.
 * No request calls a provider; the King answers petitions at its next strategic review.
 */
public final class PlayerDesk {
    private static final int TICKS_PER_SECOND = 20;
    private final KingdomHost host;
    private final ContractWork contracts;
    private final Map<UUID, Long> lastSpoke = new HashMap<>();

    public PlayerDesk(KingdomHost host, ContractWork contracts) {
        this.host = host;
        this.contracts = contracts;
    }

    /** True when the text was a request (or a sanctioned trade) and has been answered here. */
    public boolean handle(ServerPlayer player, String id, String text) {
        KingdomState state = host.standing(id);
        if (state == null) return false;
        String name = player.getName().getString(), uuid = player.getUUID().toString();
        String lower = text.toLowerCase(Locale.ROOT);
        if ((lower.startsWith("trade ") || lower.startsWith("deliver ")) && state.relations().foreign().sanctionsPlayer(name, uuid)) {
            PlayerContact.tell(player, "[" + id + "] This kingdom sanctions you and will not trade with you.");
            return true;
        }
        MinecraftServer server = player.level().getServer();
        long day = host.day(server);
        try {
            ChatRequest request = ChatRequest.parse(text);
            if (request == null) return false;
            String reply = perform(server, player, id, state, request, day);
            PlayerContact.tell(player, "[" + id + "] " + reply);
            host.save();
        } catch (IllegalArgumentException refused) {
            PlayerContact.tell(player, "[" + id + "] " + refused.getMessage());
        }
        return true;
    }

    /** Whether free speech may go to the King's provider now; records it in the player's conversation when it may. */
    public boolean mayAskKing(ServerPlayer player, String id, String text) {
        KingdomState state = host.standing(id);
        if (state == null) return true;
        PlayerSettings settings = PlayerSettings.active();
        if (!settings.allowKingChat()) {
            PlayerContact.tell(player, "Speaking with Kings is disabled on this server. " + ChatRequest.USAGE);
            return false;
        }
        MinecraftServer server = player.level().getServer();
        long now = server.getTickCount();
        Long last = lastSpoke.get(player.getUUID());
        if (last != null && now - last < (long) settings.kingChatCooldownSeconds() * TICKS_PER_SECOND) {
            PlayerContact.tell(player, "Wait " + (settings.kingChatCooldownSeconds() - (now - last) / TICKS_PER_SECOND) + "s before speaking to a King again.");
            return false;
        }
        // Kept across reconnects so relogging does not skip the cooldown; entries older than the longest cooldown are dropped.
        lastSpoke.values().removeIf(tick -> now - tick > (long) PlayerSettings.MAX_CHAT_COOLDOWN_SECONDS * TICKS_PER_SECOND);
        lastSpoke.put(player.getUUID(), now);
        state.relations().players().conversations.add(player.getUUID().toString(), player.getName().getString(), host.day(server), "you", text);
        com.swishhyy.artificialsovereignty.notify.DiscordFeed.playerSpoke(player.getName().getString(),
            com.swishhyy.artificialsovereignty.world.SovereigntyGame.discordLabel(id, state), host.day(server), text);
        return true;
    }

    /** The King's spoken answer to a player who addressed it. */
    public void recordReply(String id, ServerPlayer player, String speech) {
        KingdomState state = host.kingdoms().get(id);
        if (state != null)
            state.relations().players().conversations.add(player.getUUID().toString(), player.getName().getString(),
                host.day(player.level().getServer()), "King", speech);
    }


    private String perform(MinecraftServer server, ServerPlayer player, String id, KingdomState state, ChatRequest request, long day) {
        PlayerRelations relations = state.relations().players();
        String name = player.getName().getString(), uuid = player.getUUID().toString();
        return switch (request.verb()) {
            case PROPOSE, APPLY, PETITION -> file(server, player, id, state, request, day);
            case SETTLE -> settle(server, player, id, state, request.argument(), day);
            case WITHDRAW -> {
                relations.petitions.withdraw(request.argument(), uuid, day);
                yield "Withdrew petition " + request.argument() + ".";
            }
            case ACCEPT -> contracts.accept(player, state, request.argument(), day);
            case ABANDON -> contracts.abandon(player, state, request.argument());
            case CLAIM -> contracts.claim(server, player, id, state, request.argument(), day);
            case RENOUNCE -> {
                Agreements.Agreement agreement = relations.agreements.active(uuid);
                if (agreement == null) throw new IllegalArgumentException("You have no agreement with this kingdom.");
                relations.agreements.end(agreement.id, "player", day);
                PlayerContact.endAgreementStance(state.government, name, uuid, agreement.kind.stance());
                host.event(server, id, "player_agreement", name + " renounced " + agreement.kind.id() + " agreement " + agreement.id);
                host.nudge(server, state);
                yield "You renounced your " + agreement.kind.id() + " agreement.";
            }
            case PETITIONS -> {
                var mine = relations.petitions.of(uuid);
                yield mine.isEmpty() ? "You have no petitions here." : "Your petitions: " + mine;
            }
            case HISTORY -> {
                Conversations.Log log = relations.conversations.of(uuid);
                yield log == null || log.lines.isEmpty() ? "No conversation yet." : String.join("\n", log.lines);
            }
        };
    }

    private String file(MinecraftServer server, ServerPlayer player, String id, KingdomState state, ChatRequest request, long day) {
        PlayerSettings settings = PlayerSettings.active();
        String name = player.getName().getString(), uuid = player.getUUID().toString();
        if (!settings.allowPetitions()) throw new IllegalArgumentException("Petitions to Kings are disabled on this server.");
        if (state.relations().foreign().sanctionsPlayer(name, uuid)) throw new IllegalArgumentException("This kingdom sanctions you and hears no petitions.");
        if (request.kind() == Petition.Kind.TRADE) {
            if (!settings.allowTrading()) throw new IllegalArgumentException("Player trading is disabled on this server.");
            request.gives().keySet().forEach(InventoryExchange::item);
            request.wants().keySet().forEach(InventoryExchange::item);
        }
        if (request.kind().agreement() && !settings.allowAgreements()) throw new IllegalArgumentException("Agreements with Kings are disabled on this server.");
        if (request.kind() == Petition.Kind.CITIZENSHIP) {
            var world = host.configuration();
            if (!world.rules().allowPlayerJoining() || world.world().membershipMode().equals("deny"))
                throw new IllegalArgumentException("Player membership is disabled.");
            if ("member".equals(state.members.get(name))) throw new IllegalArgumentException("You are already a member.");
        }
        Petition petition = state.relations().players().petitions.file(uuid, name, request.kind(), request.argument(),
            request.gives() == null ? Map.of() : request.gives(), request.wants() == null ? Map.of() : request.wants(), request.text(), day);
        state.relations().players().conversations.add(uuid, name, day, "you", "filed petition " + petition);
        host.event(server, id, "petition", name + " filed petition " + petition.id + " (" + petition.kind.id() + ")");
        host.nudge(server, state);
        return "Petition " + petition.id + " filed; the King answers at its next review. It lapses after " + com.swishhyy.artificialsovereignty.players.Petitions.PENDING_DAYS + " days unanswered.";
    }

    /** Settles an accepted or countered trade beside the King, or accepts an agreement the King offered. */
    private String settle(MinecraftServer server, ServerPlayer player, String id, KingdomState state, String petitionId, long day) {
        PlayerRelations relations = state.relations().players();
        String name = player.getName().getString(), uuid = player.getUUID().toString();
        Petition petition = relations.petitions.settleable(petitionId, uuid);
        if (state.relations().foreign().sanctionsPlayer(name, uuid)) throw new IllegalArgumentException("This kingdom sanctions you; nothing can be settled.");
        if (petition.kind == Petition.Kind.TRADE) {
            if (!PlayerSettings.active().allowTrading()) throw new IllegalArgumentException("Player trading is disabled on this server.");
            Citizen king = host.king(server, state);
            if (!PlayerContact.nearKing(player, king) || state.government.hostileToPlayer(name, uuid))
                throw new IllegalArgumentException("Approach a friendly King (within 4 blocks) to settle.");
            Exchange exchange = petition.exchange();
            var missing = exchange.playerShortfall(item -> InventoryExchange.count(player.getInventory(), item));
            if (!missing.isEmpty()) throw new IllegalArgumentException("You still need " + missing + " (plain items only).");
            if (!exchange.kingShortfall(item -> InventoryExchange.count(king.getInventory(), item)).isEmpty())
                throw new IllegalArgumentException("The King cannot pay right now; nothing was taken.");
            if (!InventoryExchange.execute(player.getInventory(), king.getInventory(), exchange))
                throw new IllegalArgumentException("Not enough inventory space on one side; nothing was exchanged.");
            relations.petitions.settled(petitionId, day);
            PlayerContact.note(state, player, day, "traded", "petition " + petitionId);
            host.event(server, id, "trade", name + " settled trade " + petitionId + ": gave " + petition.fromPlayer + ", received " + petition.fromKing);
            return "Trade " + petitionId + " settled: gave " + petition.fromPlayer + ", received " + petition.fromKing + ".";
        }
        if (!PlayerSettings.active().allowAgreements()) throw new IllegalArgumentException("Agreements with Kings are disabled on this server.");
        Agreements.Agreement agreement = relations.agreements.activate(uuid, name, petition.kind, day);
        relations.petitions.settled(petitionId, day);
        PlayerContact.setStance(state.government, name, uuid, petition.kind.stance());
        PlayerContact.note(state, player, day, "agreement", petition.kind.id() + " " + agreement.id);
        host.event(server, id, "player_agreement", name + " accepted the King's " + petition.kind.id() + " offer; agreement " + agreement.id);
        host.nudge(server, state);
        return "You and King " + id + " are now in a " + petition.kind.id() + " agreement (" + agreement.id + "). Harming its people breaks it.";
    }
}
