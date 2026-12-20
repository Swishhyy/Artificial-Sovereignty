package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import java.util.Map;

/**
 * Places one carried raw item on a free slot of a lit campfire within reach; the campfire cooks it with
 * the live campfire recipes and drops the result beside itself for collect_items, as in vanilla.
 */
public final class CampfireAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        var item = RegistryIds.item(Arguments.required(arguments, "item", "raw item ID to cook"));
        BlockPos pos = Workstations.findEditable(context, state -> state.is(BlockTags.CAMPFIRES) && state.getValue(CampfireBlock.LIT));
        if (pos == null || !(context.level().getBlockEntity(pos) instanceof CampfireBlockEntity campfire)) {
            context.report().accept("campfire needs a lit campfire within 3 blocks that this kingdom may edit.");
            return Outcome.FAILURE;
        }
        var inventory = context.actor().getInventory();
        int slot = CarriedStacks.find(inventory, item);
        if (slot < 0 || !campfire.placeFood(context.level(), context.actor(), inventory.getItem(slot))) return Outcome.FAILURE;
        inventory.setChanged();
        return Outcome.SUCCESS;
    }
}
