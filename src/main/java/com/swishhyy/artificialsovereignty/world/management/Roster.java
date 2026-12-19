package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.server.MinecraftServer;
import java.util.HashMap;
import java.util.Map;

/** Kingdom roster as the management model sees it. Unloaded citizens stay listed; only death removes them. */
final class Roster {
    private Roster() {}

    /** Each living worker and the King mapped to the template it is actively running, or null when idle. */
    static Map<String, String> activity(KingdomState kingdom) {
        Map<String, String> activity = new HashMap<>();
        for (CitizenState worker : kingdom.workers) activity.put(worker.uuid, active(worker));
        if (kingdom.kingUuid != null) activity.put(kingdom.kingUuid, active(kingdom.kingBehavior));
        return activity;
    }

    private static String active(CitizenState citizen) {
        return citizen == null || citizen.completed ? null : citizen.template;
    }

    static boolean isWorker(KingdomState kingdom, String uuid) {
        return kingdom.workers.stream().anyMatch(worker -> uuid.equals(worker.uuid));
    }

    static long day(MinecraftServer server) {
        return server.overworld().getGameTime() / 24000L;
    }
}
