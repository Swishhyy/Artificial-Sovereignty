package com.swishhyy.artificialsovereignty.world.management;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.management.Department;
import com.swishhyy.artificialsovereignty.management.DepartmentOrder;
import com.swishhyy.artificialsovereignty.management.Management;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.Map;

/** Applies the "departments" field. Members must be living citizens; the King is never a department member. */
public final class DepartmentsDecision implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        Map<String, Department> orders = DepartmentOrder.parseAll(value);
        var kingdom = context.kingdom();
        orders.forEach((name, department) -> {
            if (department != null) for (String member : department.members)
                if (!Roster.isWorker(kingdom, member))
                    throw new IllegalArgumentException("department " + name + " member " + member + " is not a citizen of this kingdom");
        });
        (kingdom.management == null ? new Management() : kingdom.management.copy()).applyDepartmentOrders(orders);
        return () -> kingdom.management().applyDepartmentOrders(DepartmentOrder.parseAll(value));
    }
}
