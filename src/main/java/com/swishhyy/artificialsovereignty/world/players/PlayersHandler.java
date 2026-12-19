package com.swishhyy.artificialsovereignty.world.players;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.players.Agreements;
import com.swishhyy.artificialsovereignty.players.Petition;
import com.swishhyy.artificialsovereignty.players.PlayerRelations;
import com.swishhyy.artificialsovereignty.players.PlayerSettings;
import com.swishhyy.artificialsovereignty.players.PlayersOrders;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.chat.KingdomChat;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Applies "players": checks every order on copies of the petition and agreement books, then applies and tells the players. */
public final class PlayersHandler implements DecisionHandler {
    private static final int MAX_MEMBERS = 128;

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        PlayersOrders orders = PlayersOrders.parse(value);
        orders.itemIds().forEach(InventoryExchange::item);
        KingdomState kingdom = context.kingdom();
        PlayerRelations relations = kingdom.relations().players();
        long day = context.day();
        PlayerSettings settings = PlayerSettings.active();
        if (!orders.offers().isEmpty() && !settings.allowAgreements())
            throw new IllegalArgumentException("players.offer: agreements with players are disabled on this server");
        var draftPetitions = relations.petitions.copy();
        orders.answers().forEach((id, answer) -> draftPetitions.answer(id, answer.decision(), answer.reply(), answer.playerGives(), answer.kingGives(), day));
        Agreements draftAgreements = relations.agreements.copy();
        for (String id : orders.answers().keySet()) {
            Petition petition = relations.petitions.get(id);
            if (!orders.answers().get(id).decision().equals("accept")) continue;
            requireAllowed(context, kingdom, relations, petition, settings);
            if (petition.kind.agreement()) draftAgreements.activate(petition.player, petition.name, petition.kind, day);
        }
        Map<PlayersOrders.Offer, String> offerUuids = new LinkedHashMap<>();
        for (PlayersOrders.Offer offer : orders.offers()) {
            String uuid = PlayerContact.uuidOf(context.server(), kingdom, offer.player());
            if (uuid == null) throw new IllegalArgumentException("players.offer: " + offer.player() + " is not online and has never spoken with you");
            draftPetitions.offer(uuid, offer.player(), offer.kind(), offer.note(), day);
            offerUuids.put(offer, uuid);
        }
        for (String id : orders.end()) draftAgreements.end(id, "king", day);
        Map<String, String> warned = new LinkedHashMap<>();
        for (String name : orders.warn().keySet()) {
            String uuid = PlayerContact.uuidOf(context.server(), kingdom, name);
            if (uuid == null) throw new IllegalArgumentException("players.warn: " + name + " is not online and has never spoken with you");
            warned.put(name, uuid);
        }
        long newAppointments = orders.appoint().entrySet().stream()
            .filter(e -> !e.getValue().equals(PlayersOrders.NO_OFFICE) && !relations.appointments.containsKey(e.getKey())).count();
        if (relations.appointments.size() + newAppointments > PlayerRelations.MAX_APPOINTMENTS)
            throw new IllegalArgumentException("players.appoint: at most " + PlayerRelations.MAX_APPOINTMENTS + " appointed players");
        return () -> apply(context, kingdom, orders, offerUuids, warned, day);
    }

    /** Accepting must respect the server's rules and the kingdom's bounds, so applying cannot fail. */
    private static void requireAllowed(DecisionContext context, KingdomState kingdom, PlayerRelations relations, Petition petition,
                                       PlayerSettings settings) {
        String where = "players.answer." + petition.id + ": ";
        switch (petition.kind) {
            case CITIZENSHIP -> {
                if (!context.config().rules().allowPlayerJoining() || context.config().world().membershipMode().equals("deny"))
                    throw new IllegalArgumentException(where + "the server does not allow player membership");
                if (kingdom.members.size() >= MAX_MEMBERS && !kingdom.members.containsKey(petition.name))
                    throw new IllegalArgumentException(where + "membership is full (" + MAX_MEMBERS + ")");
            }
            case OFFICE -> {
                if (relations.appointments.size() >= PlayerRelations.MAX_APPOINTMENTS && !relations.appointments.containsKey(petition.name))
                    throw new IllegalArgumentException(where + "at most " + PlayerRelations.MAX_APPOINTMENTS + " appointed players");
            }
            case PEACE, ALLIANCE, NON_AGGRESSION -> {
                if (!settings.allowAgreements()) throw new IllegalArgumentException(where + "agreements with players are disabled on this server");
            }
            case TRADE -> { }
        }
    }

    private static void apply(DecisionContext context, KingdomState kingdom, PlayersOrders orders,
                              Map<PlayersOrders.Offer, String> offerUuids, Map<String, String> warned, long day) {
        MinecraftServer server = context.server();
        PlayerRelations relations = kingdom.relations().players();
        String self = context.kingId();
        orders.answers().forEach((id, answer) -> {
            relations.petitions.answer(id, answer.decision(), answer.reply(), answer.playerGives(), answer.kingGives(), day);
            Petition petition = relations.petitions.get(id);
            if (petition.status == Petition.Status.SETTLED) grant(context, kingdom, petition, day);
            tell(server, relations, petition.player, petition.name, day, "petition " + id + " " + petition.status.name().toLowerCase(java.util.Locale.ROOT)
                + (petition.reply == null ? "" : ": " + petition.reply)
                + (petition.status.open() ? ". Settle it beside the King with \"@" + self + " settle " + id + "\"." : "."));
        });
        offerUuids.forEach((offer, uuid) -> {
            Petition petition = relations.petitions.offer(uuid, offer.player(), offer.kind(), offer.note(), day);
            tell(server, relations, uuid, offer.player(), day, "King " + self + " offers you a " + offer.kind().id() + " agreement"
                + (offer.note() == null ? "" : ": " + offer.note()) + ". Accept with \"@" + self + " settle " + petition.id + "\".");
            context.events().append(self, "player_agreement", "Offered " + offer.kind().id() + " to " + offer.player() + " as " + petition.id);
        });
        for (String id : orders.end()) {
            Agreements.Agreement agreement = relations.agreements.end(id, "king", day);
            PlayerContact.endAgreementStance(kingdom.government, agreement.name, agreement.player, agreement.kind.stance());
            tell(server, relations, agreement.player, agreement.name, day, "King " + self + " ended your " + agreement.kind.id() + " agreement.");
            context.events().append(self, "player_agreement", "Ended " + agreement);
        }
        orders.appoint().forEach((name, office) -> {
            if (office.equals(PlayersOrders.NO_OFFICE)) relations.appointments.remove(name);
            else relations.appointments.put(name, office);
            context.events().append(self, "appointment", name + (office.equals(PlayersOrders.NO_OFFICE) ? " dismissed from office" : " appointed " + office));
        });
        if (orders.announce() != null) {
            relations.announce(day, orders.announce());
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                player.sendSystemMessage(KingdomChat.proclamation(self, orders.announce()));
            context.events().append(self, "proclamation", orders.announce());
        }
        orders.warn().forEach((name, text) -> {
            String uuid = warned.get(name);
            relations.conversations.warn(uuid, name, day, text);
            ServerPlayer player = PlayerContact.online(server, uuid);
            if (player != null) PlayerContact.tell(player, "[King " + self + " warns you] " + text);
            context.events().append(self, "warning", "Warned " + name + ": " + text);
        });
    }

    /** What an accepted non-trade petition grants. */
    private static void grant(DecisionContext context, KingdomState kingdom, Petition petition, long day) {
        PlayerRelations relations = kingdom.relations().players();
        switch (petition.kind) {
            case CITIZENSHIP -> kingdom.members.put(petition.name, "member");
            case OFFICE -> relations.appointments.put(petition.name, petition.office);
            case PEACE, ALLIANCE, NON_AGGRESSION -> {
                Agreements.Agreement agreement = relations.agreements.activate(petition.player, petition.name, petition.kind, day);
                PlayerContact.setStance(kingdom.government, petition.name, petition.player, petition.kind.stance());
                kingdom.civic().reputation.record(petition.player, petition.name, day, "agreement", petition.kind.id() + " " + agreement.id);
            }
            case TRADE -> { }
        }
        context.events().append(context.kingId(), "petition", "Granted " + petition.kind.id() + " to " + petition.name);
    }

    private static void tell(MinecraftServer server, PlayerRelations relations, String uuid, String name, long day, String text) {
        relations.conversations.add(uuid, name, day, "King", text);
        ServerPlayer player = PlayerContact.online(server, uuid);
        if (player != null) PlayerContact.tell(player, "[King] " + text);
    }
}
