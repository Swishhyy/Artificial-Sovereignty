package com.swishhyy.artificialsovereignty.world.management;

import com.swishhyy.artificialsovereignty.behavior.BehaviorInterpreter.Outcome;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.world.CitizenState;
import com.swishhyy.artificialsovereignty.world.action.ActionContext;
import com.swishhyy.artificialsovereignty.world.action.WorldAction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import java.util.HashMap;
import java.util.Map;

/** manage_department: one officer round inside the officer's own department, limited by its permissions. */
public final class ManageDepartmentAction implements WorldAction {
    @Override public Outcome perform(ActionContext context, Map<String, String> arguments) {
        var kingdom = context.kingdom();
        Management.DepartmentRound round = kingdom.management().manage(context.actor().getUUID().toString(),
            Roster.activity(kingdom), inventory(context.actor().getInventory()), kingdom.templates::containsKey,
            Roster.day(context.server()));
        String template = kingdom.management().departments.get(round.department()).defaultTemplate;
        for (CitizenState worker : kingdom.workers)
            if (round.assign().contains(worker.uuid)) worker.assign(template);
        if (round.report() != null || !round.released().isEmpty())
            context.report().accept("department " + round.department() + " assigned " + round.assign().size()
                + " idle, released " + round.released() + (round.report() == null ? "" : "; " + round.report()));
        return Outcome.SUCCESS;
    }

    private static Map<String, Integer> inventory(Container container) {
        Map<String, Integer> counts = new HashMap<>();
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            var stack = container.getItem(slot);
            if (!stack.isEmpty()) counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        }
        return counts;
    }
}
