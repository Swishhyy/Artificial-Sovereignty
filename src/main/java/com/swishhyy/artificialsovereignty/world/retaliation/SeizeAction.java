package com.swishhyy.artificialsovereignty.world.retaliation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import com.swishhyy.artificialsovereignty.world.gathering.GatheringSupport;
import com.swishhyy.artificialsovereignty.world.logistics.StorageAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.Map;

/**
 * seize_from_container: player=Name (whose goods these are said to be; must be online), x,y,z or remembered position
 * of a container, optional item=ID, count 1-64 (default 64). Walks there and takes up to count of that item (or of any
 * ordinary items) into the actor's inventory. Never in protected areas or other kingdoms' claims. One retaliation.
 */
public final class SeizeAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> args) {
        ServerPlayer player = Retaliation.target(context, args, "seize_from_container", true);
        if (player == null) return Outcome.FAILURE;
        BlockPos pos = args.containsKey("x") ? new BlockPos(Integer.parseInt(args.get("x")), Integer.parseInt(args.get("y")),
            Integer.parseInt(args.get("z"))) : context.citizen().targetBlock == null ? null : BlockPos.of(context.citizen().targetBlock);
        if (pos == null) throw new IllegalArgumentException("seize_from_container needs x,y,z or a remembered position");
        if (!context.level().isLoaded(pos) || !context.mayEdit().test(pos)) {
            context.report().accept("seize_from_container: " + pos.toShortString() + " is unloaded, protected or in another claim.");
            return Outcome.FAILURE;
        }
        if (!GatheringSupport.near(context, pos, 3)) {
            return context.actor().getNavigation().moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 1.0) ? Outcome.RUNNING : Outcome.FAILURE;
        }
        Container container = StorageAccess.containerAt(context.level(), pos);
        if (container == null) {
            context.report().accept("seize_from_container: no container at " + pos.toShortString() + ".");
            return Outcome.FAILURE;
        }
        int count = GatheringSupport.number(args, "count", 64, 1, 64);
        Item only = args.containsKey("item") ? GatheringSupport.item(args.get("item")) : null;
        int taken = 0;
        for (int slot = 0; slot < container.getContainerSize() && taken < count; slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty() || (only != null && stack.getItem() != only)) continue;
            int move = Math.min(count - taken, Math.min(stack.getCount(), PhysicalInventory.capacity(context.actor().getInventory(), stack.getItem())));
            if (move <= 0 || !PhysicalInventory.transfer(container, context.actor().getInventory(), stack.getItem(), move)) continue;
            taken += move;
        }
        if (taken == 0) {
            context.report().accept("seize_from_container: nothing to take (or no room to carry it).");
            return Outcome.FAILURE;
        }
        Retaliation.completed(context, player, "seized " + taken + " items from a container at " + pos.toShortString());
        return Outcome.SUCCESS;
    }
}
