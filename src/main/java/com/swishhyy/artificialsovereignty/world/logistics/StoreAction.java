package com.swishhyy.artificialsovereignty.world.logistics;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.logistics.StorageRegistry.StorageSite;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * store: walks to a registered storage and puts carried items in, the everyday end of a gathering job. With item=ID
 * only that item; otherwise everything carried except tools, weapons and armor (anything with durability) and the
 * comma-separated keep=ID,ID list (seeds to replant, food to eat). Stores what fits; FAILURE when nothing could be stored.
 */
public final class StoreAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        String name = args.get("storage");
        StorageSite site = StorageAccess.site(context, name);
        Set<Item> items = new LinkedHashSet<>();
        if (args.containsKey("item")) items.add(GatheringSupport.item(args.get("item")));
        else {
            Set<Item> keep = new LinkedHashSet<>();
            if (args.containsKey("keep")) for (String id : args.get("keep").split(",")) if (!id.isBlank()) keep.add(GatheringSupport.item(id.strip()));
            Container carried = context.actor().getInventory();
            for (int slot = 0; slot < carried.getContainerSize(); slot++) {
                ItemStack stack = carried.getItem(slot);
                if (!stack.isEmpty() && !stack.isDamageableItem() && !keep.contains(stack.getItem())) items.add(stack.getItem());
            }
        }
        items.removeIf(item -> PhysicalInventory.count(context.actor().getInventory(), item) == 0);
        if (items.isEmpty()) {
            context.report().accept("store: nothing to put in " + name + ".");
            return Outcome.SUCCESS;
        }
        Outcome walk = StorageAccess.walkTo(context, name, site);
        if (walk != Outcome.SUCCESS) return walk;
        Container target = StorageAccess.open(context, name, site);
        if (target == null) return Outcome.FAILURE;
        int stored = 0;
        for (Item item : items) {
            int count = Math.min(PhysicalInventory.count(context.actor().getInventory(), item), PhysicalInventory.capacity(target, item));
            if (count > 0 && PhysicalInventory.transfer(context.actor().getInventory(), target, item, count)) {
                StorageAccess.recordTransfer(context, name, target, item, count);
                stored += count;
            }
        }
        if (stored == 0) {
            context.report().accept("store: " + name + " is full; nothing carried fits.");
            return Outcome.FAILURE;
        }
        return Outcome.SUCCESS;
    }
}
