package com.swishhyy.artificialsovereignty.world.diplomacy;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * Ambassadors: citizens a King accredited to another kingdom. One standing beside that kingdom's
 * King carries correspondence both ways in messenger mode, exactly as the Kings meeting would.
 */
public final class Embassies {
    /** Same reach as messenger delivery. */
    public static final double PRESENCE_DISTANCE_SQR = 16;

    private Embassies() {}

    /** True when an ambassador of either kingdom, still its citizen and loaded, stands beside the other's King. */
    public static boolean present(MinecraftServer server, KingdomState from, KingdomState to) {
        return from != null && to != null && (accreditedBeside(server, from, to) || accreditedBeside(server, to, from));
    }

    private static boolean accreditedBeside(MinecraftServer server, KingdomState sender, KingdomState host) {
        if (sender.relations == null || sender.relations.foreign == null || host.kingUuid == null) return false;
        Entity king = loaded(server, host.kingUuid);
        if (king == null) return false;
        for (String ambassador : sender.relations.foreign.ambassadors.values()) {
            if (sender.workers.stream().noneMatch(worker -> ambassador.equals(worker.uuid))) continue;
            Entity envoy = loaded(server, ambassador);
            if (envoy != null && envoy.isAlive() && envoy.level() == king.level() && envoy.distanceToSqr(king) <= PRESENCE_DISTANCE_SQR) return true;
        }
        return false;
    }

    private static Entity loaded(MinecraftServer server, String uuid) {
        UUID id;
        try {
            id = UUID.fromString(uuid);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(id);
            if (entity != null) return entity;
        }
        return null;
    }
}
