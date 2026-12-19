package com.swishhyy.artificialsovereignty.world.crafting;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import java.util.Map;

/**
 * Vanilla composter within reach: fill adds one carried compostable item (vanilla chance to raise the
 * level); collect empties a ready composter, which pops one bone meal beside it for collect_items.
 */
public final class CompostAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        String operation = Arguments.required(arguments, "operation", "fill or collect");
        BlockPos pos = Workstations.findEditable(context, state -> state.is(Blocks.COMPOSTER));
        if (pos == null) return Outcome.FAILURE;
        var level = context.level();
        var state = level.getBlockState(pos);
        int fill = state.getValue(ComposterBlock.LEVEL);
        return switch (operation) {
            case "collect" -> {
                if (fill == ComposterBlock.READY) {
                    ComposterBlock.extractProduce(context.actor(), state, level, pos);
                    yield Outcome.SUCCESS;
                }
                yield fill == ComposterBlock.MAX_LEVEL ? Outcome.RUNNING : Outcome.FAILURE;
            }
            case "fill" -> {
                var inventory = context.actor().getInventory();
                int slot = CarriedStacks.find(inventory, RegistryIds.item(Arguments.required(arguments, "item", "compostable item ID")));
                if (slot < 0 || fill >= ComposterBlock.MAX_LEVEL) yield Outcome.FAILURE;
                var stack = inventory.getItem(slot);
                int before = stack.getCount();
                ComposterBlock.insertItem(context.actor(), state, level, stack, pos);
                if (stack.getCount() == before) {
                    context.report().accept("compost: " + RegistryIds.of(stack.getItem()) + " is not compostable.");
                    yield Outcome.FAILURE;
                }
                inventory.setChanged();
                yield Outcome.SUCCESS;
            }
            default -> throw new IllegalArgumentException("operation must be fill or collect");
        };
    }
}
