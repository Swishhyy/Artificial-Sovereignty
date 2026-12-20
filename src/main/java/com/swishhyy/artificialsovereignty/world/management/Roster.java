package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.villager.Villager;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Kingdom roster as the management model sees it. Unloaded citizens stay listed; only death removes them. */
final class Roster {
    /** Same bound the game applies to diplomatic correspondence. */
    static final int INBOX_LIMIT = 32;
    /** Action steps in one state after which an officer report calls the worker stuck. */
    private static final int STUCK_ACTION_TICKS = 100;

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

    /** What an officer can see is wrong with each worker: unloaded, hungry, finished/stopped, or stuck in one action. */
    static Map<String, String> problems(MinecraftServer server, KingdomState kingdom) {
        Map<String, String> problems = new HashMap<>();
        for (CitizenState worker : kingdom.workers) {
            String problem;
            if (entity(server, worker.uuid) == null) problem = "unloaded";
            else if (worker.completed && worker.template != null) problem = "stopped " + worker.template;
            else if (worker.actionTicks >= STUCK_ACTION_TICKS) problem = "stuck in " + worker.template;
            else if (worker.hungerDays > 0) problem = "hungry";
            else continue;
            problems.put(worker.uuid, problem);
        }
        return problems;
    }

    /** The citizen's living entity if it is loaded in any dimension, else null. */
    static Villager entity(MinecraftServer server, String uuid) {
        UUID id = UUID.fromString(uuid);
        for (ServerLevel level : server.getAllLevels())
            if (level.getEntity(id) instanceof Villager villager && villager.isAlive()) return villager;
        return null;
    }

    /** Full item IDs to counts carried in the container. */
    static Map<String, Integer> inventory(Container container) {
        Map<String, Integer> counts = new HashMap<>();
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            var stack = container.getItem(slot);
            if (!stack.isEmpty()) counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        }
        return counts;
    }

    /** Last counted contents of intact registered storage, as full item IDs. */
    static Map<String, Integer> stored(KingdomState kingdom) {
        Map<String, Integer> totals = new HashMap<>();
        if (kingdom.construction == null) return totals;
        kingdom.construction.storage().sites.values().stream().filter(site -> !site.destroyed)
            .forEach(site -> site.counts.forEach((item, count) -> totals.merge(item.contains(":") ? item : "minecraft:" + item, count, Integer::sum)));
        return totals;
    }

    static boolean isWorker(KingdomState kingdom, String uuid) {
        return kingdom.workers.stream().anyMatch(worker -> uuid.equals(worker.uuid));
    }

    static long day(MinecraftServer server) {
        return server.overworld().getGameTime() / 24000L;
    }
}
