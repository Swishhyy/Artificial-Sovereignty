package com.swishhyy.artificialsovereignty.world.navigation;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.economy.PhysicalInventory;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.BlockItem;
import java.util.Map;

/**
 * "scaffold": pillar up a temporary column of carried full blocks where the kingdom may edit, to reach
 * a ledge or work high up. The blocks are remembered; dismantle takes the column down again.
 */
public final class ScaffoldAction implements WorldAction {
    @Override
    public Outcome perform(ActionContext context, Map<String, String> arguments) {
        TemporaryBlocks.requireBuildingAllowed();
        int height = NavigationArguments.bounded(arguments, "height", 1, 1, NavigationSettings.active().maxScaffoldHeight());
        BlockItem item = TemporaryBlocks.buildingItem(arguments.get("item"));
        Villager actor = context.actor();
        if (context.actionTicks() == 1) {
            if (PhysicalInventory.count(actor.getInventory(), item) < height)
                throw new IllegalArgumentException("scaffold needs " + height + " " + arguments.get("item") + " in inventory");
            if (!actor.onGround() || actor.getVehicle() != null) throw new IllegalArgumentException("scaffold must start standing on the ground");
            actor.getNavigation().stop();
            CitizenMotion.start(actor, new PillarTask(actor.blockPosition(), height, item, context.mayEdit(), NavigationRecord.of(context.citizen())));
            return Outcome.RUNNING;
        }
        PillarTask task = CitizenMotion.task(actor, PillarTask.class);
        if (task == null) {
            context.report().accept("Scaffold interrupted at " + actor.blockPosition().toShortString());
            return Outcome.FAILURE;
        }
        return switch (task.status()) {
            case RUNNING -> Outcome.RUNNING;
            case DONE -> {
                CitizenMotion.stop(actor);
                yield Outcome.SUCCESS;
            }
            case FAILED -> {
                CitizenMotion.stop(actor);
                context.report().accept("Scaffold stopped: " + task.failure());
                yield Outcome.FAILURE;
            }
        };
    }
}
