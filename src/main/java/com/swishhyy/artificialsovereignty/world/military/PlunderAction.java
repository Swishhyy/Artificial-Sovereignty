package com.swishhyy.artificialsovereignty.world.military;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.military.WarfareSettings;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.Map;

/**
 * "plunder": take real items from a container inside the claim of a King we declared war on, into the
 * actor's own inventory (only what fits). Needs warfare.json allowWarPlunder. Logged in both kingdoms.
 */
public final class PlunderAction implements WorldAction {
    private static final int MAX_COUNT = 64;

    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        if (!WarfareSettings.active().allowWarPlunder()) throw new IllegalArgumentException("the server does not allow plunder in war");
        int count = GatheringSupport.number(arguments, "count", MAX_COUNT, 1, MAX_COUNT);
        BlockPos pos = GatheringSupport.position(context, arguments);
        String enemy = WarZone.enemyClaim(context, pos);
        Outcome approach = GatheringSupport.approach(context, pos, GatheringSupport.REACH);
        if (approach != Outcome.SUCCESS) return approach;
        if (!(context.level().getBlockEntity(pos) instanceof Container container))
            throw new IllegalArgumentException(pos.toShortString() + " is not a container");
        Item item = arguments.containsKey("item") ? GatheringSupport.item(arguments.get("item")) : firstItem(container);
        if (item == null) {
            context.report().accept("Plunder: the container at " + pos.toShortString() + " is empty");
            return Outcome.FAILURE;
        }
        int taken = Math.min(count, Math.min(PhysicalInventory.count(container, item), PhysicalInventory.capacity(context.actor().getInventory(), item)));
        if (taken < 1 || !PhysicalInventory.transfer(container, context.actor().getInventory(), item, taken)) return Outcome.FAILURE;
        container.setChanged();
        WarZone.record(context, enemy, "plundered " + taken + " " + BuiltInRegistries.ITEM.getKey(item).getPath() + " from " + enemy + " at " + pos.toShortString());
        return Outcome.SUCCESS;
    }

    /** First plain (component-free) item in the container; enchanted or named items need an explicit item and still are skipped. */
    private static Item firstItem(Container container) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!stack.isEmpty() && PhysicalInventory.count(container, stack.getItem()) > 0) return stack.getItem();
        }
        return null;
    }
}
