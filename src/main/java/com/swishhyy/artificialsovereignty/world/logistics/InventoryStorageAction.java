package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry.StorageSite;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import java.util.Map;

/** inventory_storage: walks to a registered storage and records what it really holds, with today's day. */
public final class InventoryStorageAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        String name = args.get("name");
        StorageSite site = StorageAccess.site(context, name);
        Outcome walk = StorageAccess.walkTo(context, name, site);
        if (walk != Outcome.SUCCESS) return walk;
        return StorageAccess.open(context, name, site) == null ? Outcome.FAILURE : Outcome.SUCCESS;
    }
}
