package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.MapPostProcessing;
import net.minecraft.world.level.block.Blocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Vanilla cartography table at a nearby table, on a carried filled map: clone (plus an empty map, yields
 * two copies), extend (plus paper, zooms out one scale up to the maximum) or lock (plus a glass pane).
 */
public final class CartographyAction implements WorldAction {
    private static final int MAX_SCALE = 4;

    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        String operation = Arguments.required(arguments, "operation", "clone, extend or lock");
        Item addition = switch (operation) {
            case "clone" -> Items.MAP;
            case "extend" -> Items.PAPER;
            case "lock" -> Items.GLASS_PANE;
            default -> throw new IllegalArgumentException("operation must be clone, extend or lock");
        };
        Outcome station = Workstations.reach(context, Blocks.CARTOGRAPHY_TABLE);
        if (station != Outcome.SUCCESS) return station;
        SimpleContainer inventory = context.actor().getInventory();
        int mapSlot = CarriedStacks.find(inventory, Items.FILLED_MAP);
        List<CarriedStacks.Take> extra = CarriedStacks.plain(inventory, addition, 1);
        if (mapSlot < 0 || extra == null) return Outcome.FAILURE;
        ItemStack map = inventory.getItem(mapSlot);
        var data = MapItem.getSavedData(map, context.level());
        if (data == null) return Outcome.FAILURE;
        ItemStack result;
        if (operation.equals("clone")) result = map.copyWithCount(2);
        else {
            if (data.locked || operation.equals("extend") && data.scale >= MAX_SCALE) return Outcome.FAILURE;
            result = map.copyWithCount(1);
            result.set(DataComponents.MAP_POST_PROCESSING, operation.equals("extend") ? MapPostProcessing.SCALE : MapPostProcessing.LOCK);
            result.onCraftedBySystem(context.level());
        }
        List<CarriedStacks.Take> takes = new ArrayList<>(extra);
        takes.add(new CarriedStacks.Take(mapSlot, 1));
        return CarriedStacks.exchange(inventory, takes, List.of(result)) ? Outcome.SUCCESS : Outcome.FAILURE;
    }
}
