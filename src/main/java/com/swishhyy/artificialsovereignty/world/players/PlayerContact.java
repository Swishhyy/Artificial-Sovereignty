package com.swishhyy.artificialsovereignty.world.players;

import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import com.swishhyy.artificialsovereignty.entity.Citizen;

/** Small shared rules for dealing with one player: messages, ledger facts, stance writes and name lookup. */
public final class PlayerContact {
    /** Players deal in person: within four blocks of the King, as for trades and taxes. */
    public static final double NEAR_KING_DISTANCE_SQR = 16;
    public static final String NEUTRAL = "neutral";
    /** Mirrors Government's relationship table limit. */
    private static final int MAX_RELATIONSHIPS = 128;

    private PlayerContact() {}

    /** King and player text reaches players only as literal text. */
    public static void tell(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    public static void note(KingdomState state, ServerPlayer player, long day, String kind, String detail) {
        state.civic().reputation.record(player.getUUID().toString(), player.getName().getString(), day, kind, detail);
    }

    public static boolean nearKing(ServerPlayer player, Citizen king) {
        return king != null && king.level() == player.level() && player.distanceToSqr(king) <= NEAR_KING_DISTANCE_SQR && !player.isSpectator();
    }

    /**
     * Sets the stance under the key the King already uses for this player: the UUID entry if one
     * exists, else the name, so a later "player:Name" order from the King is not shadowed. A full
     * relationship table leaves the stance unchanged.
     */
    public static void setStance(Government government, String name, String uuid, String stance) {
        String byUuid = "player:" + uuid;
        String subject = government.relationships.containsKey(byUuid) ? byUuid : "player:" + name;
        if (government.relationships.size() < MAX_RELATIONSHIPS || government.relationships.containsKey(subject))
            government.setRelationship(subject, stance);
    }

    /** Returns the stance to neutral only if it is still the one the agreement set, so hostility set meanwhile stays. */
    public static void endAgreementStance(Government government, String name, String uuid, String agreementStance) {
        if (agreementStance.equals(government.playerStance(name, uuid))) setStance(government, name, uuid, NEUTRAL);
    }

    /** UUID of an online player with this name, else of a player the kingdom has spoken with, else null. */
    public static String uuidOf(MinecraftServer server, KingdomState state, String name) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        return online != null ? online.getUUID().toString() : state.relations().players().conversations.uuidOf(name);
    }

    /** The online player with this UUID, or null. */
    public static ServerPlayer online(MinecraftServer server, String uuid) {
        try {
            return server.getPlayerList().getPlayer(UUID.fromString(uuid));
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }
}
