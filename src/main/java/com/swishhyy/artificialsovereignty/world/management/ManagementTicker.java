package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import java.util.function.BiConsumer;

/** Once-per-kingdom-pass upkeep of the optional management layer: emergencies and task reservations. */
public final class ManagementTicker {
    private ManagementTicker() {}

    /** @param events receives (category, summary) for the kingdom's event log */
    public static void tick(MinecraftServer server, KingdomState kingdom, BiConsumer<String, String> events) {
        if (kingdom.management == null) return;
        long tick = server.getTickCount();
        String ended = EmergencyCoordinator.expire(kingdom, tick);
        if (ended != null) events.accept("emergency", ended);
        int changed = EmergencyCoordinator.apply(kingdom);
        if (changed > 0) events.accept("emergency", changed + " citizens switched between emergency and regular templates");
        TaskReservations.renew(server, kingdom, tick);
    }
}
