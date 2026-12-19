package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.construction.ConstructionProject;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry.StorageSite;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import java.util.Map;

/**
 * haul: carries items from one registered storage to another (or to a project's storage) on foot.
 * Picks up the missing amount (reserved against other workers), then walks to the target and deposits.
 * Items the hauler already carries count toward the load, so a haul interrupted by a restart resumes.
 */
public final class HaulAction implements WorldAction {
    static final int MAX_COUNT = 64;
    private static final String PROJECT_PREFIX = "project:";

    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        String fromName = args.get("from");
        String toName = destination(context, args.get("to"));
        if (toName.equals(fromName)) throw new IllegalArgumentException("haul needs two different storages");
        StorageSite from = StorageAccess.site(context, fromName);
        com.swishhyy.artificialsovereignty.world.governance.StorageOwnership.requireAccess(context, fromName);
        StorageSite to = StorageAccess.site(context, toName);
        Item item = GatheringSupport.item(args.get("item"));
        int count = GatheringSupport.number(args, "count", 1, 1, MAX_COUNT);
        int carried = PhysicalInventory.count(context.actor().getInventory(), item);
        if (carried < count) {
            Outcome pickup = StorageAccess.take(context, fromName, from, item, count - carried, count - carried);
            return pickup == Outcome.SUCCESS ? Outcome.RUNNING : pickup;
        }
        Outcome walk = StorageAccess.walkTo(context, toName, to);
        if (walk != Outcome.SUCCESS) return walk;
        Container target = StorageAccess.open(context, toName, to);
        if (target == null) return Outcome.FAILURE;
        int room = PhysicalInventory.capacity(target, item);
        if (room < count) {
            context.report().accept("Storage " + toName + " has room for only " + room + " " + StorageAccess.key(item)
                + "; the hauler keeps the " + count + " it carries.");
            return Outcome.FAILURE;
        }
        if (!PhysicalInventory.transfer(context.actor().getInventory(), target, item, count)) return Outcome.FAILURE;
        StorageAccess.registry(context).record(toName, StorageAccess.count(target), StorageAccess.day(context));
        return Outcome.SUCCESS;
    }

    /** A storage name, or project:ID meaning that project's storage. */
    private static String destination(ActionContext context, String to) {
        if (to == null) throw new IllegalArgumentException("haul needs to=<storage> or to=project:<id>");
        if (!to.startsWith(PROJECT_PREFIX)) return to;
        var construction = context.kingdom().construction;
        ConstructionProject project = construction == null ? null : construction.projects.get(to.substring(PROJECT_PREFIX.length()));
        if (project == null || project.storage == null) {
            context.report().accept("haul to " + to + ": no such project, or it has no storage.");
            throw new IllegalArgumentException("Unknown project storage " + to);
        }
        return project.storage;
    }
}
