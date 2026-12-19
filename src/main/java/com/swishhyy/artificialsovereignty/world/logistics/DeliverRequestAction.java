package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.MaterialRequest;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.logistics.MaterialRequests;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry.StorageSite;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.construction.Sites;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.item.Item;
import java.util.Map;

/**
 * deliver_request: works off one load (up to 64) of the King's highest-priority open material request
 * (or id=&lt;request&gt;) with a real haul, and records the delivery; the request closes once complete.
 */
public final class DeliverRequestAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        if (context.actionTicks() == 1) context.citizen().journey = null;
        var requests = context.kingdom().economy().requests;
        String id = args.containsKey("id") ? args.get("id") : MaterialRequests.next(requests);
        MaterialRequest request = id == null ? null : requests.get(id);
        if (request == null) {
            context.report().accept(id == null ? "No open material requests." : "No material request " + id + ".");
            return Outcome.FAILURE;
        }
        if (projectGone(context, request.to)) {
            // The King cancelled the project: close its request so it stops blocking the queue; carried items stay with the hauler.
            requests.remove(id);
            SovereigntyGame.logEvent(context.server(), context.kingId(), "logistics", "Material request " + id + " closed after "
                + request.delivered + "/" + request.count + " " + request.item + ": " + request.to + " no longer exists");
            return Outcome.FAILURE;
        }
        Item item = GatheringSupport.item(request.item);
        String to = HaulAction.destination(context, request.to);
        int load = Math.min(HaulAction.MAX_COUNT, request.remaining());
        boolean loaded = PhysicalInventory.count(context.actor().getInventory(), item) >= load;
        String from = request.from != null || loaded ? request.from : source(context, request.item, to);
        if (from == null && !loaded) {
            context.report().accept("Request " + id + ": no counted storage in this dimension holds " + request.item
                + " (count storages with inventory_storage, or gather it).");
            return Outcome.FAILURE;
        }
        Outcome haul = HaulAction.haul(context, from, to, item, load, args.get("route"));
        if (haul != Outcome.SUCCESS) return haul;
        request.delivered += load;
        if (request.remaining() == 0) {
            requests.remove(id);
            SovereigntyGame.logEvent(context.server(), context.kingId(), "logistics",
                "Material request " + id + " complete: " + request.count + " " + request.item + " delivered to " + request.to);
        }
        return Outcome.SUCCESS;
    }

    private static boolean projectGone(ActionContext context, String to) {
        if (!to.startsWith(HaulAction.PROJECT_PREFIX)) return false;
        var construction = context.kingdom().construction;
        return construction == null || !construction.projects.containsKey(to.substring(HaulAction.PROJECT_PREFIX.length()));
    }

    /** The intact counted storage in the actor's dimension, other than the target, indexing the most of the item. */
    private static String source(ActionContext context, String item, String target) {
        String dimension = Sites.dimension(context.level());
        String best = null;
        int most = 0;
        for (Map.Entry<String, StorageSite> entry : StorageAccess.registry(context).sites.entrySet()) {
            StorageSite site = entry.getValue();
            int indexed = site.indexed(item);
            if (entry.getKey().equals(target) || site.destroyed || !site.dimension.equals(dimension) || indexed <= most) continue;
            best = entry.getKey();
            most = indexed;
        }
        return best;
    }
}
