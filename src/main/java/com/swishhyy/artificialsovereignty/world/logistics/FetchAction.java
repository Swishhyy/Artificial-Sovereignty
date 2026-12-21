package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry.StorageSite;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.governance.StorageOwnership;
import net.minecraft.world.item.Item;
import java.util.Map;

/** fetch: the opposite of store. Walks to a registered storage and takes items until {@code count} are carried. */
public final class FetchAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        Item item = GatheringSupport.item(args.get("item"));
        int count = GatheringSupport.number(args, "count", 1, 1, HaulAction.MAX_COUNT);
        int carried = PhysicalInventory.count(context.actor().getInventory(), item);
        return carried >= count ? Outcome.SUCCESS : fetch(context, args.get("storage"), item, count - carried);
    }

    /** One step of taking up to {@code wanted} (at least one) from the named storage. */
    public static Outcome fetch(ActionContext context, String storage, Item item, int wanted) {
        StorageSite site = StorageAccess.site(context, storage);
        StorageOwnership.requireAccess(context, storage);
        return StorageAccess.take(context, storage, site, item, 1, wanted);
    }

    /** How many the storage holds: counted now where loaded, else as last recorded. */
    public static int known(ActionContext context, String storage, Item item) {
        StorageSite site = StorageAccess.site(context, storage);
        var visible = StorageAccess.peek(context.level(), site);
        return visible != null ? PhysicalInventory.count(visible, item) : site.indexed(StorageAccess.key(item));
    }
}
