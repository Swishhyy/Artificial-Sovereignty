package com.swishhyy.artificialsovereignty.world.management;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.management.TaskOrder;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.List;

/** Applies the "tasks" field. Templates and departments are resolved at claim time, so one decision may create both. */
public final class TasksDecision implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        List<TaskOrder> orders = TaskOrder.parseAll(value);
        var kingdom = context.kingdom();
        for (TaskOrder order : orders) {
            String assignee = order.specification() == null ? null : order.specification().assignee;
            if (assignee != null && !assignee.equals(kingdom.kingUuid) && !Roster.isWorker(kingdom, assignee))
                throw new IllegalArgumentException("task " + order.id() + " assignee " + assignee + " is not a citizen of this kingdom");
        }
        long day = context.day();
        (kingdom.management == null ? new Management() : kingdom.management.copy())
            .applyTaskOrders(orders, day);
        // Re-parsed so the live board never shares objects with the rehearsal copy.
        return () -> kingdom.management().applyTaskOrders(TaskOrder.parseAll(value), day);
    }
}
