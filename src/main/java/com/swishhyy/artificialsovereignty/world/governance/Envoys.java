package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import java.util.UUID;

/** Whether two Kings may exchange correspondence under the server's communication mode. */
public final class Envoys {
    /** Same reach as messenger delivery of ordinary diplomacy. */
    static final double MESSENGER_DISTANCE_SQR = 16;

    private Envoys() {}

    public static boolean canCorrespond(MinecraftServer server, ModConfiguration config, KingdomState from, KingdomState to) {
        if (!"messenger".equals(config.world().communication())) return true;
        Entity sender = loaded(server, from.kingUuid);
        Entity recipient = loaded(server, to.kingUuid);
        return sender != null && recipient != null && sender.level() == recipient.level()
            && sender.distanceToSqr(recipient) <= MESSENGER_DISTANCE_SQR
            || com.swishhyy.artificialsovereignty.world.diplomacy.Embassies.present(server, from, to);
    }

    private static Entity loaded(MinecraftServer server, String uuid) {
        if (uuid == null) return null;
        UUID id = UUID.fromString(uuid);
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(id);
            if (entity != null) return entity;
        }
        return null;
    }
}
