package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.construction.Materials;
import com.swishhyy.artificialsovereignty.logistics.ItemReservations;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry.StorageSite;
import com.swishhyy.artificialsovereignty.management.Task;
import com.swishhyy.artificialsovereignty.management.TaskStatus;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.behavior.ActionStep;
import net.minecraft.server.MinecraftServer;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.Map;
import java.util.TreeMap;

/**
 * Tasks with "reserve" hold their required items in that registered storage for the claimant, so other
 * workers' haul and build fetches leave them alone. Holds are renewed every kingdom pass against the storage's
 * last counted contents, minus what the claimant already carries; shortfalls are recorded as the task's unmet.
 */
final class TaskReservations {
    private TaskReservations() {}

    static void renew(MinecraftServer server, KingdomState kingdom, long tick) {
        if (kingdom.management == null) return;
        for (Task task : kingdom.management.tasks.values()) {
            if (task.reserve == null) continue;
            String holder = task.status == TaskStatus.CLAIMED ? task.claimant : null;
            StorageSite site = kingdom.construction == null ? null : kingdom.construction.storage().sites.get(task.reserve);
            if (task.reservedBy != null && (!task.reservedBy.equals(holder) || site == null)) {
                if (site != null) drop(kingdom.construction.storage().reservations(), task, site, tick);
                task.reservedBy = null;
            }
            if (holder == null) {
                task.unmet = null;
                continue;
            }
            if (site == null || site.destroyed) {
                task.unmet = new TreeMap<>(task.requires);
                continue;
            }
            Citizen claimant = Roster.entity(server, holder);
            // An unloaded claimant cannot fetch anything; its last hold lasts until the lease runs out.
            if (claimant == null) continue;
            task.unmet = hold(kingdom.construction.storage().reservations(), task, site, holder, ActionStep.carried(claimant), tick);
            task.reservedBy = holder;
        }
    }

    private static Map<String, Integer> hold(ItemReservations reservations, Task task, StorageSite site, String holder,
                                             Map<String, Integer> carried, long tick) {
        Map<String, Integer> unmet = new TreeMap<>();
        task.requires.forEach((item, needed) -> {
            String key = Materials.key(item);
            int wanted = Math.max(0, needed - carried.getOrDefault(item, 0));
            int free = site.indexed(key) - reservations.reservedByOthers(task.reserve, key, holder, tick);
            int held = Math.max(0, Math.min(wanted, free));
            reservations.reserve(task.reserve, key, holder, held, site.indexed(key), tick);
            if (held < wanted) unmet.put(item, wanted - held);
        });
        return unmet.isEmpty() ? null : unmet;
    }

    /** Replaces the former holder's holds on these items with empty ones, leaving its other reservations alone. */
    private static void drop(ItemReservations reservations, Task task, StorageSite site, long tick) {
        task.requires.keySet().forEach(item ->
            reservations.reserve(task.reserve, Materials.key(item), task.reservedBy, 0, site.indexed(Materials.key(item)), tick));
    }
}
